package com.dharmalabs.enquiry.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dharmalabs.enquiry.domain.Budget;
import com.dharmalabs.enquiry.domain.DraftStatus;
import com.dharmalabs.enquiry.domain.EnquiryStatus;
import com.dharmalabs.enquiry.domain.LeadBand;
import com.dharmalabs.enquiry.domain.ScoreItem;
import com.dharmalabs.enquiry.domain.ServiceType;
import com.dharmalabs.enquiry.domain.Timeline;
import com.dharmalabs.enquiry.service.ConflictException;
import com.dharmalabs.enquiry.service.CreateResult;
import com.dharmalabs.enquiry.service.DraftNotFoundException;
import com.dharmalabs.enquiry.service.EnquiryNotFoundException;
import com.dharmalabs.enquiry.service.EnquiryService;
import com.dharmalabs.enquiry.web.dto.DraftReplyResponse;
import com.dharmalabs.enquiry.web.dto.EnquiryResponse;
import com.dharmalabs.enquiry.web.dto.PageResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** The rate limits are raised because these tests share one client address. AccessControlTest covers them. */
@WebMvcTest(controllers = EnquiryController.class, properties = {
        "app.rate-limit.per-client-per-minute=1000",
        "app.rate-limit.global-per-minute=1000"})
@Import(TestApiKey.class)
class EnquiryControllerTest {

    private static final String BASE = "/api/v1/enquiries";
    private static final UUID ID = UUID.fromString("7f8c1a52-3a55-4a0e-9a55-0b8c1f6f2d11");
    private static final Instant NOW = Instant.parse("2026-12-29T10:00:00Z");
    private static final String VALID = """
            {"name": "Asha Rao", "email": "asha@example.com", "serviceType": "WEBSITE",
             "message": "We are a small bakery and need a simple website."}
            """;

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private EnquiryService service;

    @Test
    void createReturns201WithALocation() throws Exception {
        when(service.create(any(), isNull())).thenReturn(new CreateResult(enquiry(EnquiryStatus.NEW), true));

        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", BASE + "/" + ID))
                .andExpect(content().json("""
                        {"id": "%s", "status": "NEW"}
                        """.formatted(ID), JsonCompareMode.STRICT));
    }

    /** A replay must not reveal what has happened since, such as a person marking the enquiry as spam. */
    @Test
    void replayReturns200WithTheSameReceipt() throws Exception {
        when(service.create(any(), eq("form-123"))).thenReturn(new CreateResult(enquiry(EnquiryStatus.SPAM), false));

        mvc.perform(post(BASE).header("Idempotency-Key", "form-123")
                        .contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"id": "%s", "status": "NEW"}
                        """.formatted(ID), JsonCompareMode.STRICT));
    }

    @Test
    void reusedKeyReturns409() throws Exception {
        when(service.create(any(), any())).thenThrow(new ConflictException("already used"));

        mvc.perform(post(BASE).header("Idempotency-Key", "form-123")
                        .contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isConflict())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("already used"));
    }

    @Test
    void createListsEveryInvalidField() throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name": " ", "email": "nope", "phone": "call me", "message": "too short"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.phone").value("must be a valid phone number"))
                .andExpect(jsonPath("$.errors.serviceType").exists())
                .andExpect(jsonPath("$.errors.message").exists());
        verifyNoInteractions(service);
    }

    @Test
    void createRejectsNullCharacters() throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name": "a\\u0000b", "businessName": "a\\u0000b", "email": "asha@example.com",
                         "serviceType": "WEBSITE", "message": "We need a website \\u0000 for our bakery"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.businessName").exists())
                .andExpect(jsonPath("$.errors.message").exists());
        verifyNoInteractions(service);
    }

    @Test
    void createAcceptsAMessageWithSeveralLines() throws Exception {
        when(service.create(any(), isNull())).thenReturn(new CreateResult(enquiry(EnquiryStatus.NEW), true));

        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content(VALID.replace("bakery and", "bakery.\\n\\nWe")))
                .andExpect(status().isCreated());
    }

    @Test
    void createRejectsABadIdempotencyKey() throws Exception {
        mvc.perform(post(BASE).header("Idempotency-Key", "has spaces")
                        .contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['Idempotency-Key']").exists());
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "not json",
            "{\"serviceType\": \"ROCKETS\"}",
            "{\"name\": \"Asha\", \"score\": 100}"})
    void createRejectsUnreadableBodies(String body) throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        verifyNoInteractions(service);
    }

    @Test
    void listPassesTheFilters() throws Exception {
        when(service.list(EnquiryStatus.NEW, 30, 1, 5))
                .thenReturn(new PageResponse<>(List.of(enquiry(EnquiryStatus.NEW)), 1, 5, 6, 2));

        mvc.perform(get(BASE).param("status", "NEW").param("minScore", "30").param("page", "1").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.totalItems").value(6))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void listHasDefaults() throws Exception {
        when(service.list(null, 0, 0, 20)).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mvc.perform(get(BASE)).andExpect(status().isOk()).andExpect(jsonPath("$.items", hasSize(0)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"minScore=101", "minScore=-1", "page=-1", "size=0", "size=101", "status=LOST", "page=x"})
    void listRejectsBadParameters(String query) throws Exception {
        mvc.perform(get(BASE + "?" + query)).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void getReturnsTheEnquiry() throws Exception {
        when(service.get(ID)).thenReturn(enquiry(EnquiryStatus.TRIAGED));

        mvc.perform(get(BASE + "/" + ID)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("TRIAGED"))
                .andExpect(jsonPath("$.score").value(35))
                .andExpect(jsonPath("$.band").value("COLD"))
                .andExpect(jsonPath("$.scoreBreakdown[0].rule").value("service_match"))
                .andExpect(jsonPath("$.createdAt").value("2026-12-29T10:00:00Z"));
    }

    @Test
    void getReturns404ForAnUnknownId() throws Exception {
        when(service.get(ID)).thenThrow(new EnquiryNotFoundException(ID));

        mvc.perform(get(BASE + "/" + ID)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail", containsString(ID.toString())));
    }

    @Test
    void getReturns400ForAMalformedId() throws Exception {
        mvc.perform(get(BASE + "/not-a-uuid")).andExpect(status().isBadRequest());
    }

    @Test
    void changeStatusReturnsTheEnquiry() throws Exception {
        when(service.changeStatus(ID, EnquiryStatus.TRIAGED)).thenReturn(enquiry(EnquiryStatus.TRIAGED));

        mvc.perform(patch(BASE + "/" + ID + "/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"TRIAGED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("TRIAGED"));
    }

    @Test
    void changeStatusReturns409ForAForbiddenMove() throws Exception {
        when(service.changeStatus(ID, EnquiryStatus.CLOSED)).thenThrow(new ConflictException("Cannot move"));

        mvc.perform(patch(BASE + "/" + ID + "/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"CLOSED\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void changeStatusReturns409WhenAnotherRequestWins() throws Exception {
        when(service.changeStatus(ID, EnquiryStatus.TRIAGED)).thenThrow(new OptimisticLockingFailureException("stale"));

        mvc.perform(patch(BASE + "/" + ID + "/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"TRIAGED\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail", containsString("another request")));
    }

    @Test
    void changeStatusNeedsAStatus() throws Exception {
        mvc.perform(patch(BASE + "/" + ID + "/status").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.status").exists());
    }

    @Test
    void createDraftReturns201() throws Exception {
        when(service.createDraft(ID)).thenReturn(draft());

        mvc.perform(post(BASE + "/" + ID + "/draft-reply")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.template").value("WARM")).andExpect(jsonPath("$.body").value("Hi Asha"));
    }

    @Test
    void listDraftsReturnsThem() throws Exception {
        when(service.listDrafts(ID)).thenReturn(List.of(draft()));

        mvc.perform(get(BASE + "/" + ID + "/drafts")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void editDraftPassesTheTrimmedTextAndVersion() throws Exception {
        UUID draftId = UUID.randomUUID();
        when(service.editDraft(ID, draftId, "Hello Asha", 2)).thenReturn(draft());

        mvc.perform(put(BASE + "/" + ID + "/drafts/" + draftId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\": \"  Hello Asha \", \"version\": 2}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"body\": \"  \", \"version\": 0}", "{\"body\": \"Hi\"}",
            "{\"body\": \"a\\u0000b\", \"version\": 0}",
            "{\"body\": \"Hi\", \"version\": 0, \"status\": \"APPROVED\"}"})
    void editDraftRejectsBadRequests(String json) throws Exception {
        mvc.perform(put(BASE + "/" + ID + "/drafts/" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void approveDraftNeedsAVersion() throws Exception {
        mvc.perform(post(BASE + "/" + ID + "/drafts/" + UUID.randomUUID() + "/approve")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.version").exists());
        verifyNoInteractions(service);
    }

    @Test
    void approveDraftReturns404ForAnUnknownDraft() throws Exception {
        UUID draftId = UUID.randomUUID();
        when(service.approveDraft(ID, draftId, 0)).thenThrow(new DraftNotFoundException(draftId));

        mvc.perform(post(BASE + "/" + ID + "/drafts/" + draftId + "/approve")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\": 0}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.detail", containsString(draftId.toString())));
    }

    private static DraftReplyResponse draft() {
        return new DraftReplyResponse(UUID.randomUUID(), ID, LeadBand.WARM, "Hi Asha", DraftStatus.DRAFT, 0, NOW, NOW,
                null);
    }

    private static EnquiryResponse enquiry(EnquiryStatus status) {
        return new EnquiryResponse(ID, "Asha Rao", "asha@example.com", null, null, ServiceType.WEBSITE,
                Budget.NOT_STATED, Timeline.NOT_STATED, "We need a website", 35, LeadBand.COLD,
                List.of(new ScoreItem("service_match", 25, "Asks for a service on offer")), List.of(),
                status, NOW, NOW);
    }
}
