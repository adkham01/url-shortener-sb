package com.url.shortener.repository;

import com.url.shortener.dtos.ClickEventDto;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Clicks per day, counted by the database. Both queries use the
 * (url_mapping_id, click_date) index and never load individual clicks.
 */
@Repository
@RequiredArgsConstructor
public class ClickAnalyticsRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public List<ClickEventDto> dailyClicks(long urlMappingId, LocalDateTime from, LocalDateTime to) {
        return jdbc.query("""
                        SELECT DATE(click_date) AS day, COUNT(*) AS clicks
                        FROM click_event
                        WHERE url_mapping_id = :id AND click_date >= :from AND click_date < :to
                        GROUP BY DATE(click_date)
                        ORDER BY day
                        """,
                Map.of("id", urlMappingId, "from", from, "to", to),
                (rs, i) -> new ClickEventDto(rs.getObject("day", LocalDate.class), rs.getLong("clicks")));
    }

    public Map<LocalDate, Long> dailyClicksForUser(long userId, LocalDateTime from, LocalDateTime to) {
        Map<LocalDate, Long> result = new TreeMap<>();
        jdbc.query("""
                        SELECT DATE(c.click_date) AS day, COUNT(*) AS clicks
                        FROM click_event c
                        JOIN url_mapping m ON m.id = c.url_mapping_id
                        WHERE m.user_id = :userId AND c.click_date >= :from AND c.click_date < :to
                        GROUP BY DATE(c.click_date)
                        """,
                Map.of("userId", userId, "from", from, "to", to),
                rs -> {
                    result.put(rs.getObject("day", LocalDate.class), rs.getLong("clicks"));
                });
        return result;
    }
}
