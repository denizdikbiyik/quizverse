package com.quizverse.wallet.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.quizverse.chassis.events.DomainEventPublisher;
import com.quizverse.chassis.events.EventEnvelope;
import com.quizverse.chassis.events.EventFactory;
import com.quizverse.chassis.events.Topics;
import com.quizverse.chassis.outbox.IdempotentConsumer;
import com.quizverse.wallet.domain.LedgerEntry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * Credits are only ever changed in reaction to messages:
 * - choreography: UserRegistered (+3), PaymentSucceeded (+package), LeaderboardRewarded (+3/2/1)
 * - orchestration: DebitCredits / RefundCredits commands from the StartAttempt saga, answered on wallet.replies
 */
@Component
public class WalletConsumers {

    private final EventFactory events;
    private final IdempotentConsumer idempotent;
    private final WalletService wallet;
    private final DomainEventPublisher publisher;
    private final int signupBonus;

    public WalletConsumers(EventFactory events, IdempotentConsumer idempotent, WalletService wallet,
                           DomainEventPublisher publisher, @Value("${wallet.signup-bonus:3}") int signupBonus) {
        this.events = events;
        this.idempotent = idempotent;
        this.wallet = wallet;
        this.publisher = publisher;
        this.signupBonus = signupBonus;
    }

    @KafkaListener(topics = {Topics.USER_EVENTS, Topics.PAYMENT_EVENTS, Topics.LEADERBOARD_EVENTS})
    @Transactional
    public void onEvent(String message) {
        EventEnvelope e = events.parse(message);
        if (!idempotent.firstTime("wallet-events", e.eventId())) {
            return;
        }
        JsonNode p = e.payload();
        switch (e.eventType()) {
            case "UserRegistered" -> wallet.apply(p.path("userId").asText(), signupBonus, LedgerEntry.Type.SIGNUP_BONUS,
                    null, "signup:" + p.path("userId").asText(), "Hoş geldin bonusu", null);
            case "PaymentSucceeded" -> wallet.apply(p.path("userId").asText(), p.path("credits").asInt(),
                    LedgerEntry.Type.PURCHASE, p.path("paymentId").asText(), "payment:" + p.path("paymentId").asText(),
                    "Kredi satın alma: " + p.path("packageName").asText(""), null);
            case "LeaderboardRewarded" -> wallet.apply(p.path("userId").asText(), p.path("credits").asInt(),
                    LedgerEntry.Type.LEADERBOARD_REWARD, p.path("rewardId").asText(), "reward:" + p.path("rewardId").asText(),
                    p.path("rank").asInt() + ". sıra ödülü: " + p.path("quizTitle").asText(""), null);
            default -> { }
        }
    }

    @KafkaListener(topics = Topics.WALLET_COMMANDS)
    @Transactional
    public void onCommand(String message) {
        EventEnvelope e = events.parse(message);
        if (!idempotent.firstTime("wallet-commands", e.eventId())) {
            return;
        }
        JsonNode p = e.payload();
        String attemptId = p.path("attemptId").asText();
        String userId = p.path("userId").asText();
        int amount = p.path("amount").asInt();
        switch (e.eventType()) {
            case "DebitCredits" -> {
                WalletService.Outcome o = wallet.apply(userId, -amount, LedgerEntry.Type.QUIZ_DEBIT, attemptId,
                        "attempt-debit:" + attemptId, p.path("reason").asText("Quiz"), userId);
                if (o == WalletService.Outcome.INSUFFICIENT) {
                    publisher.publish(Topics.WALLET_REPLIES, "CreditsDebitFailed", "Wallet", attemptId,
                            Map.of("attemptId", attemptId, "userId", userId, "reason", "INSUFFICIENT_CREDITS"));
                } else {
                    publisher.publish(Topics.WALLET_REPLIES, "CreditsDebited", "Wallet", attemptId,
                            Map.of("attemptId", attemptId, "userId", userId, "amount", amount));
                }
            }
            case "RefundCredits" -> wallet.apply(userId, amount, LedgerEntry.Type.REFUND, attemptId,
                    "attempt-refund:" + attemptId, p.path("reason").asText("İade"), null);
            default -> { }
        }
    }
}
