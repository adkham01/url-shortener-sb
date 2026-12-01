package com.url.shortener.service;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/** What a redirect needs, small enough to cache in Redis. */
public record ShortLink(long id, String originalUrl, LocalDateTime expiresAt) implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    public boolean isExpired(LocalDateTime now) {
        return expiresAt != null && !now.isBefore(expiresAt);
    }
}
