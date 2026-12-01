package com.url.shortener.repository;

import com.url.shortener.models.ClickEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ClickEventRepository extends JpaRepository<ClickEvent, Long> {
    @Modifying
    @Query("delete from ClickEvent c where c.urlMapping.id = :urlMappingId")
    int deleteByUrlMappingId(@Param("urlMappingId") Long urlMappingId);
}
