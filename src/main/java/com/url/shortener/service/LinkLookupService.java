package com.url.shortener.service;

import com.url.shortener.repository.UrlMappingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Short code to target URL, cached in Redis so most redirects never reach MySQL.
 * Unknown codes aren't cached. Updates and deletes evict the entry.
 */
@Service
@RequiredArgsConstructor
public class LinkLookupService {
    public static final String CACHE = "links";

    private final UrlMappingRepository repository;

    @Cacheable(cacheNames = CACHE, key = "#shortUrl", unless = "#result == null")
    public Optional<ShortLink> find(String shortUrl) {
        return repository.findByShortUrl(shortUrl)
                .map(m -> new ShortLink(m.getId(), m.getOriginalUrl(), m.getExpiresAt()));
    }

    @CacheEvict(cacheNames = CACHE, key = "#shortUrl")
    public void evict(String shortUrl) {
    }
}
