package com.url.shortener.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record CreateUrlRequest(
        @Schema(description = "An absolute http or https URL", example = "https://example.com/a/very/long/link")
        @NotBlank @Size(max = 2048)
        String originalUrl,

        @Schema(description = "Optional. Generated when missing", example = "spring-sale", nullable = true)
        @Pattern(regexp = "^[A-Za-z0-9_-]{4,32}$",
                message = "must be 4 to 32 letters, digits, '_' or '-'")
        String customCode,

        @Schema(description = "Optional. The link returns 410 Gone after this time", example = "2027-01-31T23:59:59", nullable = true)
        @Future
        LocalDateTime expiresAt) {
}
