package com.url.shortener.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The OpenAPI document at /v3/api-docs and Swagger UI at /swagger-ui.html.
 * Every operation needs a JWT unless it is marked public with an empty
 * {@code @SecurityRequirements}; use "Authorize" in Swagger UI to send one.
 */
@Configuration
public class OpenApiConfig {
    public static final String BEARER_AUTH = "bearerAuth";

    @Bean
    public OpenAPI urlShortenerOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("URL Shortener API")
                        .version("v1")
                        .description("""
                                Shorten links and count their clicks.

                                1. Register with `POST /api/auth/public/register`.
                                2. Sign in with `POST /api/auth/public/login` and copy the `token`.
                                3. Click **Authorize** and paste the token.

                                Errors are RFC 9457 problem details. Validation errors add an `errors` object \
                                with one message per field.""")
                        .license(new License().name("Private")))
                .components(new Components().addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("The token from POST /api/auth/public/login")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH));
    }
}
