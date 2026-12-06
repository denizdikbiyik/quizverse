package com.quizverse.leaderboard.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.quizverse.chassis.events.EventEnvelope;
import com.quizverse.chassis.events.EventFactory;
import com.quizverse.chassis.events.Topics;
import com.quizverse.chassis.outbox.IdempotentConsumer;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
public class LeaderboardConsumers {

    private final EventFactory events;
    private final IdempotentConsumer idempotent;
    private final LeaderboardService boards;

    public LeaderboardConsumers(EventFactory events, IdempotentConsumer idempotent, LeaderboardService boards) {
        this.events = events;
        this.idempotent = idempotent;
        this.boards = boards;
    }

    @KafkaListener(topics = {Topics.ATTEMPT_EVENTS, Topics.USER_EVENTS})
    @Transactional
    public void on(String message) {
        EventEnvelope e = events.parse(message);
        if (!idempotent.firstTime("leaderboard", e.eventId())) {
            return;
        }
        JsonNode p = e.payload();
        switch (e.eventType()) {
            case "AttemptCompleted" -> {
                if (p.path("firstAttempt").asBoolean(false)) {
                    boards.recordAttempt(p.path("attemptId").asText(), p.path("userId").asText(),
                            p.path("displayName").asText("Oyuncu"), p.path("quizId").asText(), p.path("quizTitle").asText(),
                            p.path("score").asDouble(), p.path("maxScore").asDouble(), p.path("timeTakenSeconds").asInt(),
                            Instant.parse(p.path("submittedAt").asText()));
                }
            }
            case "AttemptRescored" -> boards.rescore(p.path("attemptId").asText(), p.path("score").asDouble());
            case "UserRegistered", "UserProfileUpdated" ->
                    boards.rememberName(p.path("userId").asText(), p.path("displayName").asText("Oyuncu"));
            default -> { }
        }
    }
}
