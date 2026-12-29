package com.dharmalabs.enquiry.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.UUID;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcBuilderCustomizer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

/** Gives a test context a fresh random API key and sends it on every request. */
@TestConfiguration
class TestApiKey {

    private static final String KEY = UUID.randomUUID().toString();

    @Bean
    DynamicPropertyRegistrar apiKey() {
        return registry -> registry.add("app.api-key", () -> KEY);
    }

    @Bean
    MockMvcBuilderCustomizer sendTheKey() {
        return builder -> builder.defaultRequest(get("/").header("X-API-Key", KEY));
    }
}
