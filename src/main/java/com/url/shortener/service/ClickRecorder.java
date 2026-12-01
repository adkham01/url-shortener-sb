package com.url.shortener.service;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * Takes clicks off the redirect path. A redirect only adds the click to an
 * in-memory buffer; every second the buffer is written to MySQL as one batch
 * insert plus one atomic counter update per link.
 *
 * Trade-off: clicks still in the buffer are lost if the process is killed
 * (a normal shutdown flushes them). See the development plan for a durable queue.
 */
@Slf4j
@Component
public class ClickRecorder {
    private static final int BATCH_SIZE = 5_000;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final int maxBuffered;
    private final Queue<Click> buffer = new ConcurrentLinkedQueue<>();
    private final AtomicInteger buffered = new AtomicInteger();

    record Click(long urlMappingId, LocalDateTime at) {
    }

    public ClickRecorder(JdbcTemplate jdbc,
                         TransactionTemplate transactions,
                         @Value("${app.clicks.max-buffered:100000}") int maxBuffered) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.maxBuffered = maxBuffered;
    }

    public void record(long urlMappingId) {
        if (buffered.incrementAndGet() > maxBuffered) {
            buffered.decrementAndGet();
            log.warn("Click buffer is full ({}); dropping a click for link {}", maxBuffered, urlMappingId);
            return;
        }
        buffer.add(new Click(urlMappingId, LocalDateTime.now()));
    }

    @Scheduled(fixedDelayString = "${app.clicks.flush-interval:PT1S}")
    public void scheduledFlush() {
        try {
            flush();
        } catch (RuntimeException e) {
            log.error("Failed to write clicks to the database", e);
        }
    }

    /** Writes every buffered click. Returns how many were written. */
    public synchronized int flush() {
        int total = 0;
        List<Click> batch;
        while (!(batch = drain()).isEmpty()) {
            write(batch);
            total += batch.size();
        }
        return total;
    }

    @PreDestroy
    void flushOnShutdown() {
        int written = flush();
        if (written > 0) {
            log.info("Wrote {} buffered clicks on shutdown", written);
        }
    }

    private List<Click> drain() {
        List<Click> batch = new ArrayList<>();
        Click click;
        while (batch.size() < BATCH_SIZE && (click = buffer.poll()) != null) {
            batch.add(click);
        }
        buffered.addAndGet(-batch.size());
        return batch;
    }

    private void write(List<Click> batch) {
        List<Map.Entry<Long, Long>> counts = new ArrayList<>(batch.stream()
                .collect(Collectors.groupingBy(Click::urlMappingId, Collectors.counting()))
                .entrySet());
        transactions.executeWithoutResult(status -> {
            // INSERT ... SELECT skips clicks for links deleted since the redirect.
            jdbc.batchUpdate(
                    "INSERT INTO click_event (url_mapping_id, click_date) SELECT id, ? FROM url_mapping WHERE id = ?",
                    batch, batch.size(), (ps, click) -> {
                        ps.setObject(1, click.at());
                        ps.setLong(2, click.urlMappingId());
                    });
            jdbc.batchUpdate(
                    "UPDATE url_mapping SET click_count = click_count + ? WHERE id = ?",
                    counts, counts.size(), (ps, entry) -> {
                        ps.setLong(1, entry.getValue());
                        ps.setLong(2, entry.getKey());
                    });
        });
    }
}
