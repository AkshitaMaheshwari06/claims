package com.chubb.claims.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The OpenAPI document is generated from the controllers and DTOs rather than hand-maintained,
 * so it cannot drift from the code. It is also the contract the Angular client's typed models
 * are written against — see ADR-005.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI claimsOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Chubb APAC Claims Platform API")
                .version("v1")
                .description("""
                        Claim lodgement, assessment and reporting.

                        Identity is supplied by the gateway via the X-User-Id header for this
                        assessment build; see ADR-006 for the production authentication path.
                        """));
    }
}
