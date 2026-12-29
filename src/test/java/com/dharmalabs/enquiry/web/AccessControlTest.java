package com.dharmalabs.enquiry.web;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dharmalabs.enquiry.domain.EnquiryStatus;
import com.dharmalabs.enquiry.service.CreateResult;
import com.dharmalabs.enquiry.service.EnquiryService;
import com.dharmalabs.enquiry.web.dto.EnquiryResponse;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** No request here sends the key unless the test adds it. Each rate limit test uses its own client address. */
@WebMvcTest(EnquiryController.class)
class AccessControlTest {

    private static final String KEY = UUID.randomUUID().toString();
    private static final String BASE = "/api/v1/enquiries";
    private static final String ONE = BASE + "/7f8c1a52-3a55-4a0e-9a55-0b8c1f6f2d11";
    private static final String VALID = """
            {"name": "Asha Rao", "email": "asha@example.com", "serviceType": "WEBSITE",
             "message": "We are a small bakery and need a simple website."}
            """;

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private EnquiryService service;

    @DynamicPropertySource
    static void apiKey(DynamicPropertyRegistry registry) {
        registry.add("app.api-key", () -> KEY);
    }

    @ParameterizedTest
    @CsvSource({
            "GET,    " + BASE,
            "GET,    " + ONE,
            "PATCH,  " + ONE + "/status",
            "POST,   " + ONE + "/draft-reply",
            "GET,    " + ONE + "/drafts",
            "PUT,    " + ONE + "/drafts/7f8c1a52-3a55-4a0e-9a55-0b8c1f6f2d11",
            "POST,   " + ONE + "/drafts/7f8c1a52-3a55-4a0e-9a55-0b8c1f6f2d11/approve",
            "DELETE, " + ONE,
            "PUT,    " + BASE,
            "POST,   " + BASE + "/",
            "OPTIONS," + BASE,
            "GET,    /actuator",
            "POST,   /actuator/health",
            "GET,    /anything-else"})
    void needsTheKey(String method, String path) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(method), path))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "ApiKey"))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("A valid X-API-Key header is required."))
                .andExpect(jsonPath("$.instance").value(path));
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "wrong", "00000000-0000-0000-0000-000000000000"})
    void refusesAWrongKey(String key) throws Exception {
        mvc.perform(request(HttpMethod.GET, BASE).header("X-API-Key", key)).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void refusesAKeyThatIsOnlyPartlyRight() throws Exception {
        for (String key : List.of(KEY.substring(0, KEY.length() - 1), KEY + "x")) {
            mvc.perform(request(HttpMethod.GET, BASE).header("X-API-Key", key)).andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(service);
    }

    @Test
    void acceptsTheRightKey() throws Exception {
        mvc.perform(request(HttpMethod.GET, ONE + "/drafts").header("X-API-Key", KEY)).andExpect(status().isOk());
    }

    /** The actuator is not part of this test context, so the point is only that the filter lets it through. */
    @Test
    void healthNeedsNoKey() throws Exception {
        int status = mvc.perform(request(HttpMethod.GET, "/actuator/health")).andReturn().getResponse().getStatus();
        assertNotEquals(401, status);
    }

    @Test
    void limitsCreatePerClient() throws Exception {
        givenCreateWorks();
        for (int i = 0; i < 10; i++) {
            mvc.perform(create("192.0.2.1")).andExpect(status().isCreated());
        }

        mvc.perform(create("192.0.2.1"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.instance").value(BASE));
        // Claiming to be someone else, or holding the key, does not reset the count.
        mvc.perform(create("192.0.2.1").header("X-Forwarded-For", "198.51.100.7").header("X-API-Key", KEY))
                .andExpect(status().isTooManyRequests());
        mvc.perform(create("192.0.2.2")).andExpect(status().isCreated());
        verify(service, times(11)).create(any(), any());
    }

    @Test
    void invalidAttemptsCountToo() throws Exception {
        for (int i = 0; i < 10; i++) {
            mvc.perform(create("192.0.2.3").content("not json")).andExpect(status().isBadRequest());
        }
        mvc.perform(create("192.0.2.3")).andExpect(status().isTooManyRequests());
        verifyNoInteractions(service);
    }

    private static MockHttpServletRequestBuilder create(String address) {
        return request(HttpMethod.POST, BASE).contentType(MediaType.APPLICATION_JSON).content(VALID)
                .with(servletRequest -> {
                    servletRequest.setRemoteAddr(address);
                    return servletRequest;
                });
    }

    private void givenCreateWorks() {
        EnquiryResponse enquiry = new EnquiryResponse(UUID.randomUUID(), "Asha Rao", "asha@example.com", null, null,
                null, null, null, "message", 35, null, List.of(), List.of(), EnquiryStatus.NEW, null, null);
        when(service.create(any(), any())).thenReturn(new CreateResult(enquiry, true));
    }
}
