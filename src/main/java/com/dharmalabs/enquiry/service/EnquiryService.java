package com.dharmalabs.enquiry.service;

import com.dharmalabs.enquiry.domain.DraftReply;
import com.dharmalabs.enquiry.domain.Enquiry;
import com.dharmalabs.enquiry.domain.EnquiryStatus;
import com.dharmalabs.enquiry.drafting.DraftReplyComposer;
import com.dharmalabs.enquiry.repository.DraftReplyRepository;
import com.dharmalabs.enquiry.repository.EnquiryRepository;
import com.dharmalabs.enquiry.scoring.LeadScorer;
import com.dharmalabs.enquiry.scoring.ScoreInput;
import com.dharmalabs.enquiry.scoring.ScoreResult;
import com.dharmalabs.enquiry.web.dto.CreateEnquiryRequest;
import com.dharmalabs.enquiry.web.dto.DraftReplyResponse;
import com.dharmalabs.enquiry.web.dto.EnquiryResponse;
import com.dharmalabs.enquiry.web.dto.PageResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EnquiryService {

    private final EnquiryRepository enquiries;
    private final DraftReplyRepository drafts;
    private final LeadScorer scorer;
    private final DraftReplyComposer composer;

    public EnquiryService(EnquiryRepository enquiries, DraftReplyRepository drafts,
                          LeadScorer scorer, DraftReplyComposer composer) {
        this.enquiries = enquiries;
        this.drafts = drafts;
        this.scorer = scorer;
        this.composer = composer;
    }

    /**
     * Deliberately not @Transactional: PostgreSQL aborts a transaction after a failed insert, and the
     * duplicate-key path below has to read the winning row afterwards.
     */
    public CreateResult create(CreateEnquiryRequest request, String idempotencyKey) {
        String hash = sha256(request.toString());
        Optional<CreateResult> replay = findReplay(idempotencyKey, hash);
        if (replay.isPresent()) {
            return replay.get();
        }

        Enquiry enquiry = new Enquiry(request.name(), request.email(), request.phone(), request.businessName(),
                request.serviceType(), request.budget(), request.timeline(), request.message(), idempotencyKey, hash);
        ScoreResult result = scorer.score(new ScoreInput(request.serviceType(), request.budget(), request.timeline(),
                request.businessName() != null, request.phone() != null, request.message()));
        enquiry.applyScore(result.score(), result.band(), result.breakdown(), result.flags());

        try {
            return new CreateResult(EnquiryResponse.from(enquiries.saveAndFlush(enquiry)), true);
        } catch (DataIntegrityViolationException e) {
            // Two requests with the same key arrived together and the other one won.
            return findReplay(idempotencyKey, hash).orElseThrow(() -> e);
        }
    }

    @Transactional(readOnly = true)
    public EnquiryResponse get(UUID id) {
        return EnquiryResponse.from(find(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<EnquiryResponse> list(EnquiryStatus status, int minScore, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id")));
        Page<Enquiry> found = status == null
                ? enquiries.findByScoreGreaterThanEqual(minScore, pageable)
                : enquiries.findByStatusAndScoreGreaterThanEqual(status, minScore, pageable);
        return PageResponse.from(found.map(EnquiryResponse::from));
    }

    @Transactional
    public EnquiryResponse changeStatus(UUID id, EnquiryStatus target) {
        Enquiry enquiry = find(id);
        if (target == EnquiryStatus.DRAFTED) {
            throw new ConflictException("Create a draft reply to move an enquiry to DRAFTED");
        }
        if (!enquiry.getStatus().canMoveTo(target)) {
            throw new ConflictException("Cannot move an enquiry from " + enquiry.getStatus() + " to " + target);
        }
        enquiry.moveTo(target);
        return EnquiryResponse.from(enquiries.saveAndFlush(enquiry));
    }

    /** Stores a draft for a human to review. There is no way to send it from here. */
    @Transactional
    public DraftReplyResponse createDraft(UUID id) {
        Enquiry enquiry = find(id);
        EnquiryStatus status = enquiry.getStatus();
        if (status != EnquiryStatus.TRIAGED && status != EnquiryStatus.DRAFTED) {
            throw new ConflictException("Drafts need a TRIAGED or DRAFTED enquiry, but this one is " + status);
        }
        DraftReply draft = drafts.save(new DraftReply(id, enquiry.getBand(), composer.compose(enquiry)));
        if (status == EnquiryStatus.TRIAGED) {
            enquiry.moveTo(EnquiryStatus.DRAFTED);
            enquiries.save(enquiry);
        }
        drafts.flush();
        return DraftReplyResponse.from(draft);
    }

    @Transactional(readOnly = true)
    public List<DraftReplyResponse> listDrafts(UUID id) {
        find(id);
        return drafts.findByEnquiryIdOrderByCreatedAtAsc(id).stream().map(DraftReplyResponse::from).toList();
    }

    /** Changes the text of a draft. The enquiry's own status does not move. */
    @Transactional
    public DraftReplyResponse editDraft(UUID id, UUID draftId, String body, int version) {
        DraftReply draft = findForReview(id, draftId, version);
        draft.edit(body);
        return DraftReplyResponse.from(drafts.saveAndFlush(draft));
    }

    /** Records that a person approved this text. Approving does not send it, and nothing else here does. */
    @Transactional
    public DraftReplyResponse approveDraft(UUID id, UUID draftId, int version) {
        DraftReply draft = findForReview(id, draftId, version);
        draft.approve();
        return DraftReplyResponse.from(drafts.saveAndFlush(draft));
    }

    private DraftReply findForReview(UUID id, UUID draftId, int version) {
        EnquiryStatus status = find(id).getStatus();
        DraftReply draft = drafts.findById(draftId)
                .filter(found -> found.getEnquiryId().equals(id))
                .orElseThrow(() -> new DraftNotFoundException(draftId));
        if (status == EnquiryStatus.CLOSED || status == EnquiryStatus.SPAM) {
            throw new ConflictException("Drafts cannot be changed once the enquiry is " + status);
        }
        if (draft.getVersion() != version) {
            throw new ConflictException("This draft was changed by another request. Load it again and retry.");
        }
        return draft;
    }

    private Enquiry find(UUID id) {
        return enquiries.findById(id).orElseThrow(() -> new EnquiryNotFoundException(id));
    }

    private Optional<CreateResult> findReplay(String idempotencyKey, String hash) {
        if (idempotencyKey == null) {
            return Optional.empty();
        }
        return enquiries.findByIdempotencyKey(idempotencyKey).map(existing -> {
            if (!existing.getRequestHash().equals(hash)) {
                throw new ConflictException("This Idempotency-Key was already used for a different enquiry");
            }
            return new CreateResult(EnquiryResponse.from(existing), false);
        });
    }

    private static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required on every Java platform", e);
        }
    }
}
