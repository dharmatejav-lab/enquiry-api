package com.dharmalabs.enquiry.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dharmalabs.enquiry.domain.Budget;
import com.dharmalabs.enquiry.domain.Enquiry;
import com.dharmalabs.enquiry.domain.EnquiryStatus;
import com.dharmalabs.enquiry.domain.LeadBand;
import com.dharmalabs.enquiry.domain.ServiceType;
import com.dharmalabs.enquiry.domain.Timeline;
import com.dharmalabs.enquiry.drafting.DraftReplyComposer;
import com.dharmalabs.enquiry.repository.DraftReplyRepository;
import com.dharmalabs.enquiry.repository.EnquiryRepository;
import com.dharmalabs.enquiry.scoring.LeadScorer;
import com.dharmalabs.enquiry.web.dto.CreateEnquiryRequest;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class EnquiryServiceTest {

    private static final UUID ID = UUID.randomUUID();
    private static final String KEY = "form-123";

    @Mock
    private EnquiryRepository enquiries;
    @Mock
    private DraftReplyRepository drafts;

    private EnquiryService service;

    @BeforeEach
    void setUp() {
        service = new EnquiryService(enquiries, drafts, new LeadScorer(), new DraftReplyComposer());
    }

    @Test
    void createScoresAndSavesANewEnquiry() {
        when(enquiries.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));

        CreateResult result = service.create(request("Asha Rao"), null);

        assertThat(result.created()).isTrue();
        assertThat(result.enquiry().status()).isEqualTo(EnquiryStatus.NEW);
        assertThat(result.enquiry().score()).isEqualTo(75); // 25 + 20 + 20 + 0 + 0 + 10
        assertThat(result.enquiry().band()).isEqualTo(LeadBand.HOT);
    }

    @Test
    void sameKeyAndBodyReturnsTheOriginal() {
        Enquiry original = createdWithKey();
        when(enquiries.findByIdempotencyKey(KEY)).thenReturn(Optional.of(original));

        CreateResult replay = service.create(request("Asha Rao"), KEY);

        assertThat(replay.created()).isFalse();
        verify(enquiries).saveAndFlush(any()); // only the first call saved
    }

    @Test
    void sameKeyWithADifferentBodyIsAConflict() {
        Enquiry original = createdWithKey();
        when(enquiries.findByIdempotencyKey(KEY)).thenReturn(Optional.of(original));

        assertThatThrownBy(() -> service.create(request("Someone Else"), KEY))
                .isInstanceOf(ConflictException.class).hasMessageContaining("Idempotency-Key");
    }

    @Test
    void losingARaceOnTheSameKeyReturnsTheWinner() {
        Enquiry winner = createdWithKey();
        when(enquiries.findByIdempotencyKey(KEY)).thenReturn(Optional.empty(), Optional.of(winner));
        when(enquiries.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate key"));

        assertThat(service.create(request("Asha Rao"), KEY).created()).isFalse();
    }

    @Test
    void otherDatabaseErrorsAreNotHidden() {
        when(enquiries.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("something else"));

        assertThatThrownBy(() -> service.create(request("Asha Rao"), null))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void changeStatusFollowsTheFlow() {
        when(enquiries.findById(ID)).thenReturn(Optional.of(enquiry()));
        when(enquiries.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));

        assertThat(service.changeStatus(ID, EnquiryStatus.TRIAGED).status()).isEqualTo(EnquiryStatus.TRIAGED);
    }

    @ParameterizedTest
    @EnumSource(value = EnquiryStatus.class, names = {"NEW", "DRAFTED", "CLOSED"})
    void changeStatusRejectsOtherMovesFromNew(EnquiryStatus target) {
        when(enquiries.findById(ID)).thenReturn(Optional.of(enquiry()));

        assertThatThrownBy(() -> service.changeStatus(ID, target)).isInstanceOf(ConflictException.class);
        verify(enquiries, never()).saveAndFlush(any());
    }

    @Test
    void draftedIsOnlyReachedByCreatingADraft() {
        when(enquiries.findById(ID)).thenReturn(Optional.of(enquiry(EnquiryStatus.TRIAGED)));

        assertThatThrownBy(() -> service.changeStatus(ID, EnquiryStatus.DRAFTED))
                .isInstanceOf(ConflictException.class).hasMessageContaining("draft reply");
    }

    @Test
    void creatingADraftMovesATriagedEnquiryToDrafted() {
        Enquiry enquiry = enquiry(EnquiryStatus.TRIAGED);
        when(enquiries.findById(ID)).thenReturn(Optional.of(enquiry));
        when(drafts.save(any())).thenAnswer(call -> call.getArgument(0));

        assertThat(service.createDraft(ID).body()).startsWith("Hi Asha,");
        assertThat(enquiry.getStatus()).isEqualTo(EnquiryStatus.DRAFTED);
    }

    @Test
    void aDraftedEnquiryCanHaveAnotherDraft() {
        Enquiry enquiry = enquiry(EnquiryStatus.TRIAGED, EnquiryStatus.DRAFTED);
        when(enquiries.findById(ID)).thenReturn(Optional.of(enquiry));
        when(drafts.save(any())).thenAnswer(call -> call.getArgument(0));

        service.createDraft(ID);

        assertThat(enquiry.getStatus()).isEqualTo(EnquiryStatus.DRAFTED);
    }

    @ParameterizedTest
    @EnumSource(value = EnquiryStatus.class, names = {"NEW", "SPAM"})
    void draftsNeedATriagedEnquiry(EnquiryStatus status) {
        Enquiry enquiry = status == EnquiryStatus.NEW ? enquiry() : enquiry(status);
        when(enquiries.findById(ID)).thenReturn(Optional.of(enquiry));

        assertThatThrownBy(() -> service.createDraft(ID)).isInstanceOf(ConflictException.class);
        verify(drafts, never()).save(any());
    }

    @Test
    void unknownIdsAreNotFound() {
        when(enquiries.findById(ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(ID)).isInstanceOf(EnquiryNotFoundException.class);
        assertThatThrownBy(() -> service.listDrafts(ID)).isInstanceOf(EnquiryNotFoundException.class);
    }

    /** Creates an enquiry through the service, so it carries the real request hash. */
    private Enquiry createdWithKey() {
        when(enquiries.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        service.create(request("Asha Rao"), KEY);
        ArgumentCaptor<Enquiry> saved = ArgumentCaptor.forClass(Enquiry.class);
        verify(enquiries).saveAndFlush(saved.capture());
        return saved.getValue();
    }

    private static CreateEnquiryRequest request(String name) {
        return new CreateEnquiryRequest(name, "asha@example.com", null, null, ServiceType.WEBSITE,
                Budget.BETWEEN_25K_AND_75K, Timeline.WITHIN_1_MONTH,
                "We are a small bakery and we need a simple website with a menu.");
    }

    private static Enquiry enquiry(EnquiryStatus... moves) {
        Enquiry enquiry = new Enquiry("Asha Rao", "asha@example.com", null, null, ServiceType.WEBSITE,
                Budget.NOT_STATED, Timeline.NOT_STATED, "We need a simple website", null, "hash");
        enquiry.applyScore(50, LeadBand.WARM, List.of(), List.of());
        for (EnquiryStatus move : moves) {
            enquiry.moveTo(move);
        }
        return enquiry;
    }
}
