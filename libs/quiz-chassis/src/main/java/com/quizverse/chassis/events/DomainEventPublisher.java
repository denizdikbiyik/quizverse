package com.quizverse.chassis.events;

/**
 * Publishes domain events / commands. The JDBC implementation writes to the transactional outbox
 * so that the state change and the message are committed atomically (Microservices Patterns 3.3.7).
 */
public interface DomainEventPublisher {

    /** Publish an event on the given topic; message key = aggregateId (keeps per-aggregate ordering). */
    EventEnvelope publish(String topic, String eventType, String aggregateType, String aggregateId, Object payload);
}
