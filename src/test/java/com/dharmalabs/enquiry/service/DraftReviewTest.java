package com.dharmalabs.enquiry.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dharmalabs.enquiry.domain.Budget;
import com.dharmalabs.enquiry.domain.DraftReply;
import com.dharmalabs.enquiry.domain.DraftStatus;
import com.dharmalabs.enquiry.domain.Enquiry;
import com.dharmalabs.enquiry.domain.EnquiryStatus;
import com.dharmalabs.enquiry.domain.LeadBand;
import com.dharmalabs.enquiry.domain.ServiceType;
import com.dharmalabs.enquiry.domain.Timeline;
import com.dharmalabs.enquiry.drafting.DraftReplyComposer;
import com.dharmalabs.enquiry.repository.DraftReplyRepository;
import com.dharmalabs.enquiry.repository.EnquiryRepository;
import com.dharmalabs.enquiry.scoring.LeadScorer;
import com.dharmalabs.enquiry.web.dto.DraftReplyResponse;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DraftReviewTest {

    private static final UUID ID = UUID.randomUUID();
    private static final UUID DRAFT_ID = UUID.randomUUID();

    @Mock
    private EnquiryRepository enquiries;
    @Mock
    private DraftReplyRepository drafts;

    private EnquiryService service;
    private Enquiry enquiry;

    @BeforeEach
    void setUp() {
        service = new EnquiryService(enquiries, drafts, new LeadScorer(), new DraftReplyComposer());
        enquiry = new Enquiry("Asha Rao", "asha@example.com", null, null, ServiceType.WEBSITE, Budget.NOT_STATED,
                Timeline.NOT_STATED, "We need a website for our bakery", null, "hash");
        enquiry.moveTo(EnquiryStatus.TRIAGED);
        enquiry.moveTo(EnquiryStatus.DRAFTED);
        when(enquiries.findById(ID)).thenReturn(Optional.of(enquiry));
    }

    @Test
    void editingChangesTheTextButNotTheEnquiry() {
        DraftReply draft = stored(ID);
        saves();

        DraftReplyResponse edited = service.editDraft(ID, DRAFT_ID, "New text", 0);

        assertThat(edited.body()).isEqualTo("New text");
        assertThat(edited.status()).isEqualTo(DraftStatus.DRAFT);
        assertThat(draft.getBody()).isEqualTo("New text");
        assertThat(enquiry.getStatus()).isEqualTo(EnquiryStatus.DRAFTED);
    }

    @Test
    void approvingRecordsWhenAndKeepsTheFirstTime() {
        stored(ID);
        saves();

        Instant first = service.approveDraft(ID, DRAFT_ID, 0).approvedAt();

        assertThat(first).isNotNull();
        assertThat(service.approveDraft(ID, DRAFT_ID, 0).approvedAt()).isEqualTo(first);
    }

    @Test
    void editingAnApprovedDraftRemovesTheApproval() {
        stored(ID).approve();
        saves();

        DraftReplyResponse edited = service.editDraft(ID, DRAFT_ID, "New text", 0);

        assertThat(edited.status()).isEqualTo(DraftStatus.DRAFT);
        assertThat(edited.approvedAt()).isNull();
    }

    @Test
    void savingTheSameTextKeepsTheApproval() {
        stored(ID).approve();
        saves();

        assertThat(service.editDraft(ID, DRAFT_ID, "Hi Asha", 0).status()).isEqualTo(DraftStatus.APPROVED);
    }

    @Test
    void aStaleVersionIsAConflict() {
        stored(ID);

        assertThatThrownBy(() -> service.approveDraft(ID, DRAFT_ID, 1)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.editDraft(ID, DRAFT_ID, "New", 1)).isInstanceOf(ConflictException.class);
        verify(drafts, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @EnumSource(value = EnquiryStatus.class, names = {"CLOSED", "SPAM"})
    void draftsOfAFinishedEnquiryCannotChange(EnquiryStatus finished) {
        stored(ID);
        enquiry.moveTo(finished);

        assertThatThrownBy(() -> service.approveDraft(ID, DRAFT_ID, 0)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.editDraft(ID, DRAFT_ID, "New", 0)).isInstanceOf(ConflictException.class);
        verify(drafts, never()).saveAndFlush(any());
    }

    @Test
    void anotherEnquirysDraftIsNotFound() {
        stored(UUID.randomUUID());

        assertThatThrownBy(() -> service.approveDraft(ID, DRAFT_ID, 0)).isInstanceOf(DraftNotFoundException.class);
        verify(drafts, never()).saveAndFlush(any());
    }

    private DraftReply stored(UUID enquiryId) {
        DraftReply draft = new DraftReply(enquiryId, LeadBand.WARM, "Hi Asha");
        when(drafts.findById(DRAFT_ID)).thenReturn(Optional.of(draft));
        return draft;
    }

    private void saves() {
        when(drafts.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    }
}
