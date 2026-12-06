package com.quizverse.wallet.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Immutable credit movement (append-only; UPDATE/DELETE blocked by a DB trigger). */
@Entity
@Table(name = "ledger_entry")
public class LedgerEntry {

    public enum Type { SIGNUP_BONUS, PURCHASE, QUIZ_DEBIT, REFUND, LEADERBOARD_REWARD, ADMIN_ADJUST }

    @Id
    private UUID id;
    @Column(name = "user_id")
    private String userId;
    private int delta;
    @Enumerated(EnumType.STRING)
    private Type type;
    @Column(name = "reference_id")
    private String referenceId;
    @Column(name = "idempotency_key")
    private String idempotencyKey;
    @Column(name = "balance_after")
    private int balanceAfter;
    private String description;
    @Column(name = "actor_id")
    private String actorId;
    @Column(name = "created_at")
    private Instant createdAt;

    protected LedgerEntry() {
    }

    public LedgerEntry(String userId, int delta, Type type, String referenceId, String idempotencyKey,
                       int balanceAfter, String description, String actorId) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.delta = delta;
        this.type = type;
        this.referenceId = referenceId;
        this.idempotencyKey = idempotencyKey;
        this.balanceAfter = balanceAfter;
        this.description = description;
        this.actorId = actorId;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getUserId() { return userId; }
    public int getDelta() { return delta; }
    public Type getType() { return type; }
    public String getReferenceId() { return referenceId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public int getBalanceAfter() { return balanceAfter; }
    public String getDescription() { return description; }
    public String getActorId() { return actorId; }
    public Instant getCreatedAt() { return createdAt; }
}
