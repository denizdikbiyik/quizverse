package com.quizverse.chassis.outbox;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Idempotent consumer (Microservices Patterns 3.3.6): records processed message ids in the
 * same transaction as the business update, so a redelivered message is ignored.
 */
public class IdempotentConsumer {

    private final JdbcTemplate jdbc;

    public IdempotentConsumer(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** @return true if this (consumer, messageId) pair is seen for the first time. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean firstTime(String consumer, String messageId) {
        int inserted = jdbc.update(
                "INSERT INTO processed_message (consumer, message_id, processed_at) VALUES (?, ?, now()) " +
                        "ON CONFLICT DO NOTHING", consumer, messageId);
        return inserted == 1;
    }
}
