package com.url.shortener.service;

import com.url.shortener.dtos.ClickEventDto;
import com.url.shortener.dtos.CreateUrlRequest;
import com.url.shortener.dtos.PageResponse;
import com.url.shortener.dtos.UpdateUrlRequest;
import com.url.shortener.dtos.UrlMappingDto;
import com.url.shortener.exception.ApiException;
import com.url.shortener.models.UrlMapping;
import com.url.shortener.repository.ClickAnalyticsRepository;
import com.url.shortener.repository.ClickEventRepository;
import com.url.shortener.repository.UrlMappingRepository;
import com.url.shortener.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class UrlMappingService {
    static final int MAX_GENERATE_ATTEMPTS = 5;
    static final int MAX_PAGE_SIZE = 100;
    static final long MAX_RANGE_DAYS = 366;

    /** Custom codes that would clash with application paths. Compared in lower case. */
    static final Set<String> RESERVED_CODES = Set.of(
            "api", "actuator", "error", "health", "login", "register", "short",
            "myurls", "totalclicks", "analytics", "favicon.ico", "robots.txt",
            "swagger-ui", "api-docs", "docs");

    private final UrlMappingRepository urlMappingRepository;
    private final ClickEventRepository clickEventRepository;
    private final ClickAnalyticsRepository analyticsRepository;
    private final UserRepository userRepository;
    private final ShortCodeGenerator codeGenerator;
    private final LinkLookupService linkLookup;
    private final TransactionTemplate transactions;

    public UrlMappingDto createShortUrl(CreateUrlRequest request, UserDetailsImpl user) {
        String originalUrl = UrlValidator.requireHttpUrl(request.originalUrl());

        if (request.customCode() != null) {
            String code = request.customCode();
            if (RESERVED_CODES.contains(code.toLowerCase(Locale.ROOT))) {
                throw ApiException.badRequest("customCode '" + code + "' is reserved");
            }
            if (urlMappingRepository.existsByShortUrl(code)) {
                throw ApiException.conflict("customCode '" + code + "' is already taken");
            }
            try {
                return toDto(save(originalUrl, code, request.expiresAt(), user), user.getUsername());
            } catch (DataIntegrityViolationException e) {
                throw ApiException.conflict("customCode '" + code + "' is already taken");
            }
        }

        // Each attempt runs in its own transaction, so a collision can be retried.
        for (int attempt = 1; attempt <= MAX_GENERATE_ATTEMPTS; attempt++) {
            try {
                return toDto(save(originalUrl, codeGenerator.generate(), request.expiresAt(), user),
                        user.getUsername());
            } catch (DataIntegrityViolationException collision) {
                // Try another code.
            }
        }
        throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Could not generate a unique short code; try again");
    }

    public PageResponse<UrlMappingDto> getUrlsByUser(UserDetailsImpl user, int page, int size) {
        PageRequest pageRequest = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdDate").and(Sort.by(Sort.Direction.DESC, "id")));
        return PageResponse.of(urlMappingRepository.findByUserId(user.getId(), pageRequest)
                .map(mapping -> toDto(mapping, user.getUsername())));
    }

    public UrlMappingDto getUrl(String shortUrl, UserDetailsImpl user) {
        return toDto(findOwned(shortUrl, user), user.getUsername());
    }

    public UrlMappingDto updateUrl(String shortUrl, UpdateUrlRequest request, UserDetailsImpl user) {
        UrlMapping mapping = findOwned(shortUrl, user);
        if (request.originalUrl() != null) {
            mapping.setOriginalUrl(UrlValidator.requireHttpUrl(request.originalUrl()));
        }
        if (request.expiresAt() != null) {
            mapping.setExpiresAt(request.expiresAt());
        }
        UrlMapping saved = urlMappingRepository.save(mapping);
        linkLookup.evict(shortUrl);
        return toDto(saved, user.getUsername());
    }

    public void deleteUrl(String shortUrl, UserDetailsImpl user) {
        UrlMapping mapping = findOwned(shortUrl, user);
        transactions.executeWithoutResult(status -> {
            clickEventRepository.deleteByUrlMappingId(mapping.getId());
            urlMappingRepository.deleteById(mapping.getId());
        });
        // Evict after the commit, so a concurrent redirect can't cache the deleted link again.
        linkLookup.evict(shortUrl);
    }

    public List<ClickEventDto> getClickEventsByDate(String shortUrl, UserDetailsImpl user,
                                                    LocalDate start, LocalDate end) {
        requireValidRange(start, end);
        UrlMapping mapping = findOwned(shortUrl, user);
        return analyticsRepository.dailyClicks(mapping.getId(), start.atStartOfDay(), end.plusDays(1).atStartOfDay());
    }

    public Map<LocalDate, Long> getTotalClicksByUserAndDate(UserDetailsImpl user, LocalDate start, LocalDate end) {
        requireValidRange(start, end);
        return analyticsRepository.dailyClicksForUser(user.getId(), start.atStartOfDay(),
                end.plusDays(1).atStartOfDay());
    }

    private UrlMapping save(String originalUrl, String code, LocalDateTime expiresAt, UserDetailsImpl user) {
        UrlMapping mapping = new UrlMapping();
        mapping.setOriginalUrl(originalUrl);
        mapping.setShortUrl(code);
        mapping.setExpiresAt(expiresAt);
        mapping.setCreatedDate(LocalDateTime.now());
        mapping.setUser(userRepository.getReferenceById(user.getId()));
        return urlMappingRepository.saveAndFlush(mapping);
    }

    /** Another user's link is reported as not found, so codes can't be probed. */
    private UrlMapping findOwned(String shortUrl, UserDetailsImpl user) {
        return urlMappingRepository.findByShortUrlAndUserId(shortUrl, user.getId())
                .orElseThrow(() -> ApiException.notFound("Short URL not found: " + shortUrl));
    }

    private static void requireValidRange(LocalDate start, LocalDate end) {
        if (end.isBefore(start)) {
            throw ApiException.badRequest("endDate must not be before startDate");
        }
        if (ChronoUnit.DAYS.between(start, end) >= MAX_RANGE_DAYS) {
            throw ApiException.badRequest("The date range can be at most " + MAX_RANGE_DAYS + " days");
        }
    }

    private static UrlMappingDto toDto(UrlMapping mapping, String username) {
        return new UrlMappingDto(mapping.getId(), mapping.getOriginalUrl(), mapping.getShortUrl(),
                mapping.getClickCount(), mapping.getCreatedDate(), mapping.getExpiresAt(), username);
    }
}
