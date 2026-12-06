package com.quizverse.chassis.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quizverse.chassis.security.CurrentUser;
import io.micrometer.tracing.Tracer;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Instant;
import java.util.UUID;

/** Builds and (de)serializes {@link EventEnvelope}s. */
public class EventFactory {

    private final ObjectMapper mapper;
    private final String source;
    private final ObjectProvider<Tracer> tracer;

    public EventFactory(ObjectMapper mapper, String source, ObjectProvider<Tracer> tracer) {
        this.mapper = mapper;
        this.source = source;
        this.tracer = tracer;
    }

    public EventEnvelope create(String eventType, String aggregateType, String aggregateId, Object payload) {
        String traceId = null;
        Tracer t = tracer.getIfAvailable();
        if (t != null && t.currentSpan() != null) {
            traceId = t.currentSpan().context().traceId();
        }
        return new EventEnvelope(UUID.randomUUID().toString(), eventType, aggregateType, aggregateId, source,
                Instant.now(), traceId, CurrentUser.idOrNull(), mapper.valueToTree(payload));
    }

    public String toJson(EventEnvelope envelope) {
        try {
            return mapper.writeValueAsString(envelope);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize event", e);
        }
    }

    public EventEnvelope parse(String json) {
        try {
            return mapper.readValue(json, EventEnvelope.class);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Malformed event envelope", e);
        }
    }

    public <T> T payload(EventEnvelope envelope, Class<T> type) {
        try {
            return mapper.treeToValue(envelope.payload(), type);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Malformed payload for " + envelope.eventType(), e);
        }
    }

    public ObjectMapper mapper() {
        return mapper;
    }
}
