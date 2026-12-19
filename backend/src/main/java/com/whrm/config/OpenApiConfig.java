package com.whrm.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Springdoc OpenAPI configuration for Swagger UI (/swagger-ui.html). */
@Configuration
public class OpenApiConfig {

    /** Configure OpenAPI metadata and Bearer JWT security scheme. */
    @Bean
    public OpenAPI whrmOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("WHRM — World Health Record Management API")
                        .version("v1")
                        .description("Consent-first health record platform with encrypted PII, "
                                + "append-only audit trail, and emergency QR access."))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
