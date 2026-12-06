package com.quizverse.attempt.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.quizverse.attempt.domain.QuizSnapshot;
import com.quizverse.attempt.domain.QuizSnapshotRepository;
import com.quizverse.chassis.events.EventEnvelope;
import com.quizverse.chassis.events.EventFactory;
import com.quizverse.chassis.events.Topics;
import com.quizverse.chassis.outbox.IdempotentConsumer;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Kafka consumers of attempt-service. Every handler is idempotent (processed_message table). */
@Component
public class EventConsumers {

    private final EventFactory events;
    private final IdempotentConsumer idempotent;
    private final QuizSnapshotRepository snapshots;
    private final AttemptService attempts;

    public EventConsumers(EventFactory events, IdempotentConsumer idempotent, QuizSnapshotRepository snapshots,
                          AttemptService attempts) {
        this.events = events;
        this.idempotent = idempotent;
        this.snapshots = snapshots;
        this.attempts = attempts;
    }

    /** Maintains the local quiz replica (incl. answer key) from catalog events. */
    @KafkaListener(topics = Topics.QUIZ_EVENTS)
    @Transactional
    public void onQuizEvent(String message) {
        EventEnvelope e = events.parse(message);
        if (!idempotent.firstTime("quiz-snapshot", e.eventId())) {
            return;
        }
        JsonNode p = e.payload();
        switch (e.eventType()) {
            case "QuizPublished", "QuizUpdated" -> {
                JsonNode s = p.path("summary");
                QuizSnapshot snap = snapshots.findById(s.path("id").asText()).orElseGet(() -> new QuizSnapshot(s.path("id").asText()));
                snap.update(s.path("title").asText(), "PUBLISHED", s.path("durationSeconds").asInt(),
                        s.path("creditCost").asInt(), s.path("maxScore").asDouble(), p.path("questions").toString());
                snapshots.save(snap);
            }
            case "QuizArchived" -> snapshots.findById(p.path("quizId").asText()).ifPresent(QuizSnapshot::archive);
            default -> { }
        }
    }

    /** Saga replies from wallet-service. */
    @KafkaListener(topics = Topics.WALLET_REPLIES)
    @Transactional
    public void onWalletReply(String message) {
        EventEnvelope e = events.parse(message);
        if (!idempotent.firstTime("wallet-replies", e.eventId())) {
            return;
        }
        UUID attemptId = UUID.fromString(e.payload().path("attemptId").asText());
        switch (e.eventType()) {
            case "CreditsDebited" -> attempts.onCreditsDebited(attemptId);
            case "CreditsDebitFailed" -> attempts.onCreditsDebitFailed(attemptId, e.payload().path("reason").asText(null));
            default -> { }
        }
    }
}
