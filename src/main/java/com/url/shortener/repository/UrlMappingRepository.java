package com.url.shortener.repository;

import com.url.shortener.models.UrlMapping;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UrlMappingRepository extends JpaRepository<UrlMapping, Long> {
    Optional<UrlMapping> findByShortUrl(String shortUrl);

    Optional<UrlMapping> findByShortUrlAndUserId(String shortUrl, Long userId);

    Page<UrlMapping> findByUserId(Long userId, Pageable pageable);

    boolean existsByShortUrl(String shortUrl);
}
