package com.quizverse.wallet.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

/** Wallet aggregate. Invariant (also a DB CHECK and an OCL constraint in the report): balance >= 0. */
@Entity
@Table(name = "wallet")
public class Wallet {

    @Id
    @Column(name = "user_id")
    private String userId;
    private int balance;
    @Version
    private long version;
    @Column(name = "updated_at")
    private Instant updatedAt;

    protected Wallet() {
    }

    /** Test fixture factory (wallets are created by a native INSERT in the service). */
    static Wallet withBalance(String userId, int balance) {
        Wallet w = new Wallet();
        w.userId = userId;
        w.balance = balance;
        return w;
    }

    public boolean canApply(int delta) {
        return balance + delta >= 0;
    }

    public void apply(int delta) {
        if (!canApply(delta)) {
            throw new IllegalStateException("Insufficient credits");
        }
        balance += delta;
        updatedAt = Instant.now();
    }

    public String getUserId() { return userId; }
    public int getBalance() { return balance; }
    public Instant getUpdatedAt() { return updatedAt; }
}
