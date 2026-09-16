package com.url.shortener.repository;

import com.url.shortener.models.ClickEvent;
import com.url.shortener.models.UrlMapping;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ClickEventRepository extends JpaRepository<ClickEvent, Long> {
    Optional<List<ClickEvent>> findByUrlMappingAndClickDateBetween(UrlMapping urlMapping,
                                                                   LocalDateTime startTime,
                                                                   LocalDateTime endTime);
    Optional<List<ClickEvent>> findByUrlMappingInAndClickDateBetween(List<UrlMapping> urlMappings,
                                                                   LocalDateTime startTime,
                                                                   LocalDateTime endTime);
}
