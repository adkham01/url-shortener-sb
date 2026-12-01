package com.url.shortener.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/** Fields left out are not changed. */
public record UpdateUrlRequest(
        @Schema(description = "New target URL", example = "https://example.com/new/target", nullable = true)
        @Size(min = 1, max = 2048)
        String originalUrl,

        @Schema(description = "New expiry time", example = "2027-06-30T23:59:59", nullable = true)
        @Future
        LocalDateTime expiresAt) {
}
