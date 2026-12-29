package com.dharmalabs.enquiry.web;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The description behind /v3/api-docs and Swagger UI. Both are off unless app.docs.enabled is true. */
@Configuration
class OpenApiConfig {

    private static final String KEY = "apiKey";

    @Bean
    OpenAPI openApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("enquiry-api")
                        .version("1")
                        .description("Takes in enquiries, scores them with fixed rules and saves draft replies. "
                                + "It never sends anything. Errors are RFC 9457 problems."))
                .components(new Components().addSecuritySchemes(KEY, new SecurityScheme()
                        .type(SecurityScheme.Type.APIKEY)
                        .in(SecurityScheme.In.HEADER)
                        .name("X-API-Key")))
                // Every operation needs the key unless it says otherwise.
                .addSecurityItem(new SecurityRequirement().addList(KEY));
    }
}
