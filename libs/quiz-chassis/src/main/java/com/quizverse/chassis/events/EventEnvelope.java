package com.quizverse.chassis.events;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;

/**
 * Standard message envelope used by every service on every Kafka topic.
 * eventId is globally unique and is used by consumers for idempotency (Microservices Patterns 3.3.6).
 */
public record EventEnvelope(
        String eventId,
        String eventType,
        String aggregateType,
        String aggregateId,
        String source,
        Instant occurredAt,
        String traceId,
        String actorId,
        JsonNode payload) {
}
