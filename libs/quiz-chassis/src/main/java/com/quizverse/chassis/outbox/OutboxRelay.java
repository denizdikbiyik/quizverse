package com.quizverse.chassis.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Polling publisher (Microservices Patterns 3.3.7 "Polling publisher").
 * Reads unpublished rows with FOR UPDATE SKIP LOCKED so several instances can run safely,
 * sends them to Kafka and marks them as published. Delivery is at-least-once; consumers are idempotent.
 */
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final JdbcTemplate jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionTemplate tx;

    public OutboxRelay(JdbcTemplate jdbc, KafkaTemplate<String, String> kafka, TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.tx = tx;
    }

    @Scheduled(fixedDelayString = "${quiz.outbox.poll-ms:300}")
    public void relay() {
        try {
            Integer sent;
            do {
                sent = tx.execute(status -> relayBatch());
            } while (sent != null && sent == 100);
        } catch (Exception e) {
            log.warn("Outbox relay failed, will retry: {}", e.getMessage());
        }
    }

    private int relayBatch() {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, topic, message_key, payload FROM outbox WHERE published_at IS NULL " +
                        "ORDER BY created_at LIMIT 100 FOR UPDATE SKIP LOCKED");
        for (Map<String, Object> row : rows) {
            try {
                kafka.send((String) row.get("topic"), (String) row.get("message_key"), (String) row.get("payload"))
                        .get(10, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new IllegalStateException("Kafka send failed for outbox row " + row.get("id"), e);
            }
            jdbc.update("UPDATE outbox SET published_at = now() WHERE id = ?", (UUID) row.get("id"));
        }
        return rows.size();
    }

    /** Housekeeping: delete published rows older than 3 days. */
    @Scheduled(cron = "0 0 3 * * *")
    public void cleanup() {
        int n = jdbc.update("DELETE FROM outbox WHERE published_at < now() - interval '3 days'");
        if (n > 0) {
            log.info("Outbox cleanup removed {} rows", n);
        }
    }
}
