package com.quizverse.payment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

/** Payment aggregate: PENDING -> SUCCEEDED | FAILED. Amount always comes from the server-side package table. */
@Entity
@Table(name = "payment")
public class Payment {

    public enum Status { PENDING, SUCCEEDED, FAILED }

    @Id
    private UUID id;
    @Column(name = "user_id")
    private String userId;
    @Column(name = "package_id")
    private String packageId;
    @Column(name = "package_name")
    private String packageName;
    private int credits;
    @Column(name = "amount_cents")
    private int amountCents;
    private String currency;
    @Enumerated(EnumType.STRING)
    private Status status;
    private String provider;
    @Column(name = "provider_ref")
    private String providerRef;
    @Column(name = "idempotency_key")
    private String idempotencyKey;
    @Column(name = "card_last4")
    private String cardLast4;
    @Column(name = "failure_reason")
    private String failureReason;
    @Column(name = "created_at")
    private Instant createdAt;
    @Column(name = "completed_at")
    private Instant completedAt;
    @Version
    private long version;

    protected Payment() {
    }

    public static Payment checkout(String userId, CreditPackage pkg, String provider, String idempotencyKey) {
        Payment p = new Payment();
        p.id = UUID.randomUUID();
        p.userId = userId;
        p.packageId = pkg.getId();
        p.packageName = pkg.getName();
        p.credits = pkg.totalCredits();
        p.amountCents = pkg.getPriceCents();
        p.currency = pkg.getCurrency();
        p.status = Status.PENDING;
        p.provider = provider;
        p.idempotencyKey = idempotencyKey;
        p.createdAt = Instant.now();
        return p;
    }

    public void succeed(String providerRef, String last4) {
        requirePending();
        this.status = Status.SUCCEEDED;
        this.providerRef = providerRef;
        this.cardLast4 = last4;
        this.completedAt = Instant.now();
    }

    public void fail(String reason, String last4) {
        requirePending();
        this.status = Status.FAILED;
        this.failureReason = reason;
        this.cardLast4 = last4;
        this.completedAt = Instant.now();
    }

    private void requirePending() {
        if (status != Status.PENDING) {
            throw new IllegalStateException("Payment already " + status);
        }
    }

    public UUID getId() { return id; }
    public String getUserId() { return userId; }
    public String getPackageId() { return packageId; }
    public String getPackageName() { return packageName; }
    public int getCredits() { return credits; }
    public int getAmountCents() { return amountCents; }
    public String getCurrency() { return currency; }
    public Status getStatus() { return status; }
    public String getProvider() { return provider; }
    public String getProviderRef() { return providerRef; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getCardLast4() { return cardLast4; }
    public String getFailureReason() { return failureReason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getCompletedAt() { return completedAt; }
}
