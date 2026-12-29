package com.dharmalabs.enquiry.web;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dharmalabs.enquiry.service.EnquiryService;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Loads the whole web application without a database, so the generated description is the real one. */
class ApiDocsTest {

    private static final String NO_DATABASE = "spring.autoconfigure.exclude="
            + "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,"
            + "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration,"
            + "org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration";

    private static final String KEY = UUID.randomUUID().toString();

    @Nested
    @SpringBootTest(properties = {NO_DATABASE, "app.docs.enabled=true"})
    @AutoConfigureMockMvc
    class SwitchedOn {

        @Autowired
        private MockMvc mvc;
        @MockitoBean
        private EnquiryService service;

        @DynamicPropertySource
        static void apiKey(DynamicPropertyRegistry registry) {
            registry.add("app.api-key", () -> KEY);
        }

        @Test
        void describesEveryEndpointAndWhichNeedTheKey() throws Exception {
            String list = "$.paths['/api/v1/enquiries']";
            mvc.perform(get("/v3/api-docs"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.paths.keys()", containsInAnyOrder("/api/v1/enquiries",
                            "/api/v1/enquiries/{id}", "/api/v1/enquiries/{id}/status",
                            "/api/v1/enquiries/{id}/draft-reply", "/api/v1/enquiries/{id}/drafts",
                            "/api/v1/enquiries/{id}/drafts/{draftId}",
                            "/api/v1/enquiries/{id}/drafts/{draftId}/approve")))
                    .andExpect(jsonPath("$.components.securitySchemes.apiKey.name").value("X-API-Key"))
                    .andExpect(jsonPath("$.security[0].apiKey").exists())
                    .andExpect(jsonPath(list + ".post.security", hasSize(0)))
                    .andExpect(jsonPath(list + ".get.security").doesNotExist())
                    .andExpect(jsonPath(list + ".post.responses.keys()",
                            containsInAnyOrder("200", "201", "400", "409", "429")))
                    .andExpect(jsonPath(list + ".post.responses['201'].content['*/*'].schema['$ref']")
                            .value("#/components/schemas/CreatedEnquiryResponse"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"/swagger-ui/index.html", "/swagger-ui/swagger-ui-bundle.js",
                "/v3/api-docs/swagger-config"})
        void servesThePageWithoutTheKey(String path) throws Exception {
            mvc.perform(get(path)).andExpect(status().isOk());
        }

        @ParameterizedTest
        @ValueSource(strings = {"/swagger-ui/../api/v1/enquiries", "/swagger-ui/..;/api/v1/enquiries",
                "/swagger-ui/%2e%2e/api/v1/enquiries", "/v3/api-docs/../../api/v1/enquiries", "/v3/api-docs.yaml"})
        void openPathsCannotBeUsedToReachAnythingElse(String path) throws Exception {
            mvc.perform(get(java.net.URI.create(path))).andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @SpringBootTest(properties = NO_DATABASE)
    @AutoConfigureMockMvc
    class ByDefault {

        @Autowired
        private MockMvc mvc;
        @MockitoBean
        private EnquiryService service;

        @DynamicPropertySource
        static void apiKey(DynamicPropertyRegistry registry) {
            registry.add("app.api-key", () -> KEY);
        }

        @ParameterizedTest
        @ValueSource(strings = {"/v3/api-docs", "/swagger-ui.html", "/swagger-ui/index.html"})
        void isOff(String path) throws Exception {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).header("X-API-Key", KEY)).andExpect(status().isNotFound());
        }
    }
}
