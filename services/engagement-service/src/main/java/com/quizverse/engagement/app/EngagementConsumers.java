package com.quizverse.engagement.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.quizverse.chassis.events.EventEnvelope;
import com.quizverse.chassis.events.EventFactory;
import com.quizverse.chassis.events.Topics;
import com.quizverse.chassis.outbox.IdempotentConsumer;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/** Engagement reacts to what happens in other services (choreography); it never calls them synchronously. */
@Component
public class EngagementConsumers {

    private final EventFactory events;
    private final IdempotentConsumer idempotent;
    private final EngagementService engagement;

    public EngagementConsumers(EventFactory events, IdempotentConsumer idempotent, EngagementService engagement) {
        this.events = events;
        this.idempotent = idempotent;
        this.engagement = engagement;
    }

    @KafkaListener(topics = {Topics.ATTEMPT_EVENTS, Topics.LEADERBOARD_EVENTS, Topics.PAYMENT_EVENTS, Topics.USER_EVENTS})
    @Transactional
    public void on(String message) {
        EventEnvelope e = events.parse(message);
        if (!idempotent.firstTime("engagement", e.eventId())) {
            return;
        }
        JsonNode p = e.payload();
        switch (e.eventType()) {
            case "AttemptCompleted" -> engagement.onAttemptCompleted(p.path("userId").asText(), p.path("displayName").asText(null),
                    p.path("attemptId").asText(), p.path("quizId").asText(), p.path("quizTitle").asText(null),
                    p.path("score").asDouble(), p.path("maxScore").asDouble(), p.path("timeTakenSeconds").asInt(),
                    p.path("durationSeconds").asInt(0), p.path("pendingReview").asBoolean(false),
                    Instant.parse(p.path("submittedAt").asText()));
            case "LeaderboardRewarded" -> engagement.onRewarded(p.path("userId").asText(), p.path("rank").asInt());
            case "PaymentSucceeded" -> engagement.onPayment(p.path("userId").asText());
            case "UserRegistered", "UserProfileUpdated" -> engagement.rememberName(p.path("userId").asText(), p.path("displayName").asText("Oyuncu"));
            default -> { }
        }
    }
}
