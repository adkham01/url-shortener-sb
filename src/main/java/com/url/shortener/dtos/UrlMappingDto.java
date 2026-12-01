package com.url.shortener.dtos;

import java.time.LocalDateTime;

public record UrlMappingDto(
        Long id,
        String originalUrl,
        String shortUrl,
        long clickCount,
        LocalDateTime createdDate,
        LocalDateTime expiresAt,
        String username) {
}
