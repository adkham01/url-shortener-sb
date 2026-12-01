package com.url.shortener.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @Schema(example = "ada") @NotBlank String username,
        @Schema(example = "change-me-123") @NotBlank String password) {
}
