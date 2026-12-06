package com.quizverse.discovery.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.quizverse.chassis.events.EventEnvelope;
import com.quizverse.chassis.events.EventFactory;
import com.quizverse.chassis.events.Topics;
import com.quizverse.discovery.es.EsClient;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;

/**
 * CQRS (Microservices Patterns 7.2): maintains the Elasticsearch read model from events of three services
 * (catalog, user, attempt). The view can be rebuilt any time by replaying the topics from the beginning.
 */
@Component
public class ProjectionUpdater {

    private final EventFactory events;
    private final EsClient es;

    public ProjectionUpdater(EventFactory events, EsClient es) {
        this.events = events;
        this.es = es;
    }

    @KafkaListener(id = "discovery-projection", autoStartup = "false",
            topics = {Topics.QUIZ_EVENTS, Topics.USER_EVENTS, Topics.ATTEMPT_EVENTS, Topics.ENGAGEMENT_EVENTS})
    public void on(String message) {
        EventEnvelope e = events.parse(message);
        switch (e.eventType()) {
            case "QuizPublished", "QuizUpdated" -> upsertQuiz(e.payload().path("summary"));
            case "QuizArchived" -> es.request("POST", "/" + IndexSetup.QUIZZES + "/_update/" + e.payload().path("quizId").asText(),
                    Map.of("doc", Map.of("status", "ARCHIVED"), "doc_as_upsert", true));
            case "UserInterestsChanged" -> es.request("PUT", "/" + IndexSetup.INTERESTS + "/_doc/" + e.payload().path("userId").asText(),
                    Map.of("userId", e.payload().path("userId").asText(), "tags", e.payload().path("interests")));
            case "AttemptCompleted" -> {
                // idempotency via ES itself: the processed-event marker can only be created once
                if (es.createIfAbsent(IndexSetup.PROCESSED, e.eventId(), Map.of("at", Instant.now().toString()))) {
                    es.request("POST", "/" + IndexSetup.QUIZZES + "/_update/" + e.payload().path("quizId").asText() + "?retry_on_conflict=5",
                            Map.of("script", Map.of("source", "ctx._source.popularity = (ctx._source.popularity == null ? 0 : ctx._source.popularity) + 1",
                                    "lang", "painless"),
                                    "upsert", Map.of("popularity", 1)));
                }
            }
            // ratings are owned by engagement-service; the read model only keeps the aggregate for display/sorting
            case "QuizRated" -> es.request("POST", "/" + IndexSetup.QUIZZES + "/_update/" + e.payload().path("quizId").asText() + "?retry_on_conflict=5",
                    Map.of("doc", Map.of("ratingAvg", e.payload().path("average").asDouble(), "ratingCount", e.payload().path("count").asLong()),
                            "doc_as_upsert", true));
            default -> { }
        }
    }

    private void upsertQuiz(JsonNode summary) {
        ObjectNode doc = summary.deepCopy();
        doc.put("status", "PUBLISHED");
        // doc_as_upsert keeps fields owned by other events (popularity) intact
        es.request("POST", "/" + IndexSetup.QUIZZES + "/_update/" + summary.path("id").asText() + "?retry_on_conflict=5",
                Map.of("doc", doc, "doc_as_upsert", true));
    }
}
