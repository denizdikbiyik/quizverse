package com.quizverse.chassis.events;

/** Kafka topic names shared by all services (one topic per aggregate type + saga channels). */
public final class Topics {
    public static final String USER_EVENTS = "user.events";
    public static final String QUIZ_EVENTS = "quiz.events";
    public static final String ATTEMPT_EVENTS = "attempt.events";
    public static final String WALLET_EVENTS = "wallet.events";
    public static final String PAYMENT_EVENTS = "payment.events";
    public static final String LEADERBOARD_EVENTS = "leaderboard.events";
    public static final String ENGAGEMENT_EVENTS = "engagement.events";
    /** Saga command channel (attempt-service -> wallet-service). */
    public static final String WALLET_COMMANDS = "wallet.commands";
    /** Saga reply channel (wallet-service -> attempt-service). */
    public static final String WALLET_REPLIES = "wallet.replies";

    private Topics() {
    }
}
