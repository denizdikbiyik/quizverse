package com.quizverse.chassis.outbox;

import com.quizverse.chassis.events.DomainEventPublisher;
import com.quizverse.chassis.events.EventEnvelope;
import com.quizverse.chassis.events.EventFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;

/**
 * Transactional outbox writer. MUST be called inside the business transaction (Propagation.MANDATORY),
 * otherwise the state change and the event could diverge.
 */
public class JdbcOutboxPublisher implements DomainEventPublisher {

    private final JdbcTemplate jdbc;
    private final EventFactory factory;

    public JdbcOutboxPublisher(JdbcTemplate jdbc, EventFactory factory) {
        this.jdbc = jdbc;
        this.factory = factory;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public EventEnvelope publish(String topic, String eventType, String aggregateType, String aggregateId, Object payload) {
        EventEnvelope env = factory.create(eventType, aggregateType, aggregateId, payload);
        jdbc.update("INSERT INTO outbox (id, topic, message_key, payload, created_at) VALUES (?::uuid, ?, ?, ?, ?)",
                env.eventId(), topic, aggregateId, factory.toJson(env), Timestamp.from(Instant.now()));
        return env;
    }
}
