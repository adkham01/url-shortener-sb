package com.url.shortener.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @Schema(example = "ada")
        @NotBlank
        @Size(min = 3, max = 50)
        @Pattern(regexp = "^[A-Za-z0-9_.-]+$", message = "may contain only letters, digits, '_', '.', and '-'")
        String username,

        @Schema(example = "ada@example.com")
        @NotBlank @Email @Size(max = 255)
        String email,

        // BCrypt uses only the first 72 bytes of a password.
        @Schema(example = "change-me-123")
        @NotBlank @Size(min = 8, max = 72)
        String password) {
}
