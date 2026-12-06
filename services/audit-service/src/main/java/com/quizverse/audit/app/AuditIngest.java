package com.quizverse.audit.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.quizverse.audit.es.EsClient;
import com.quizverse.chassis.events.EventEnvelope;
import com.quizverse.chassis.events.EventFactory;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.stereotype.Component;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * Audit logging pattern (Microservices Patterns 11.3): every message on every business topic is stored
 * immutably in Elasticsearch (monthly indices). The event id is the document id, so redelivery is harmless.
 */
@Component
public class AuditIngest {

    private static final Logger log = LoggerFactory.getLogger(AuditIngest.class);
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyy.MM").withZone(ZoneOffset.UTC);

    private final EventFactory events;
    private final EsClient es;
    private final KafkaListenerEndpointRegistry listeners;

    public AuditIngest(EventFactory events, EsClient es, KafkaListenerEndpointRegistry listeners) {
        this.events = events;
        this.es = es;
        this.listeners = listeners;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void init() {
        for (int i = 1; i <= 30; i++) {
            try {
                es.request("PUT", "/_index_template/audit-events", """
                        {"index_patterns":["audit-events-*"],"template":{"settings":{"number_of_replicas":0},
                         "mappings":{"properties":{
                          "eventId":{"type":"keyword"},"eventType":{"type":"keyword"},"aggregateType":{"type":"keyword"},
                          "aggregateId":{"type":"keyword"},"source":{"type":"keyword"},"topic":{"type":"keyword"},
                          "occurredAt":{"type":"date"},"traceId":{"type":"keyword"},"actorId":{"type":"keyword"},
                          "userId":{"type":"keyword"},"amountCents":{"type":"long"},"credits":{"type":"integer"},
                          "score":{"type":"float"},"payload":{"type":"object","enabled":false},
                          "payloadText":{"type":"text"}}}}}""");
                listeners.getListenerContainers().forEach(c -> c.start());
                return;
            } catch (Exception e) {
                log.info("Elasticsearch not ready ({}), retry {}/30", e.getMessage(), i);
                try {
                    Thread.sleep(2000);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    @KafkaListener(id = "audit-ingest", autoStartup = "false",
            topicPattern = "^(user|quiz|attempt|wallet|payment|leaderboard|engagement)\\.(events|commands|replies)$")
    public void ingest(ConsumerRecord<String, String> record) {
        EventEnvelope e = events.parse(record.value());
        JsonNode p = e.payload();
        ObjectNode doc = es.mapper().createObjectNode();
        doc.put("eventId", e.eventId());
        doc.put("eventType", e.eventType());
        doc.put("aggregateType", e.aggregateType());
        doc.put("aggregateId", e.aggregateId());
        doc.put("source", e.source());
        doc.put("topic", record.topic());
        doc.put("occurredAt", e.occurredAt().toString());
        doc.put("traceId", e.traceId());
        doc.put("actorId", e.actorId());
        String userId = p.hasNonNull("userId") ? p.path("userId").asText() : e.actorId();
        doc.put("userId", userId);
        if (p.has("amountCents")) doc.put("amountCents", p.path("amountCents").asLong());
        if (p.has("credits")) doc.put("credits", p.path("credits").asInt());
        if (p.has("delta")) doc.put("credits", p.path("delta").asInt());
        if (p.has("score") && p.path("score").isNumber()) doc.put("score", p.path("score").asDouble());
        // questions with answer keys are not copied into the audit log
        ObjectNode payload = p.deepCopy();
        payload.remove("questions");
        doc.set("payload", payload);
        String text = payload.toString();
        doc.put("payloadText", text.length() > 2000 ? text.substring(0, 2000) : text);
        es.request("PUT", "/audit-events-" + MONTH.format(e.occurredAt()) + "/_doc/" + e.eventId(), doc);
    }
}
