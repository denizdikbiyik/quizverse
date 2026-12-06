package com.quizverse.wallet.app;

import com.quizverse.chassis.events.DomainEventPublisher;
import com.quizverse.chassis.events.Topics;
import com.quizverse.chassis.web.ApiException;
import com.quizverse.wallet.domain.LedgerEntry;
import com.quizverse.wallet.domain.LedgerRepository;
import com.quizverse.wallet.domain.Wallet;
import com.quizverse.wallet.domain.WalletRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class WalletService {

    public enum Outcome { APPLIED, DUPLICATE, INSUFFICIENT }

    private final WalletRepository wallets;
    private final LedgerRepository ledger;
    private final DomainEventPublisher events;

    public WalletService(WalletRepository wallets, LedgerRepository ledger, DomainEventPublisher events) {
        this.wallets = wallets;
        this.ledger = ledger;
        this.events = events;
    }

    /**
     * The single entry point for every credit movement: row-locked, idempotent (unique idempotency key),
     * never lets the balance go negative, appends a ledger entry and emits CreditsChanged (via outbox).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Outcome apply(String userId, int delta, LedgerEntry.Type type, String referenceId, String idempotencyKey,
                         String description, String actorId) {
        if (delta == 0) {
            throw ApiException.badRequest("ZERO_DELTA", "Miktar sıfır olamaz");
        }
        if (ledger.existsByIdempotencyKey(idempotencyKey)) {
            return Outcome.DUPLICATE;
        }
        wallets.ensureExists(userId);
        Wallet w = wallets.lockByUserId(userId).orElseThrow();
        if (!w.canApply(delta)) {
            return Outcome.INSUFFICIENT;
        }
        w.apply(delta);
        LedgerEntry entry = ledger.save(new LedgerEntry(userId, delta, type, referenceId, idempotencyKey,
                w.getBalance(), description, actorId));
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("userId", userId);
        p.put("delta", delta);
        p.put("balance", w.getBalance());
        p.put("type", type.name());
        p.put("description", description);
        p.put("entryId", entry.getId().toString());
        events.publish(Topics.WALLET_EVENTS, "CreditsChanged", "Wallet", userId, p);
        return Outcome.APPLIED;
    }

    @Transactional
    public Outcome adminAdjust(String userId, int delta, String reason, String adminId) {
        Outcome o = apply(userId, delta, LedgerEntry.Type.ADMIN_ADJUST, null,
                "admin:" + java.util.UUID.randomUUID(), "Yönetici düzeltmesi: " + reason, adminId);
        if (o == Outcome.INSUFFICIENT) {
            throw ApiException.conflict("INSUFFICIENT_CREDITS", "Bakiye eksiye düşemez");
        }
        return o;
    }

    @Transactional(readOnly = true)
    public int balance(String userId) {
        return wallets.findById(userId).map(Wallet::getBalance).orElse(0);
    }

    @Transactional(readOnly = true)
    public Page<LedgerEntry> transactions(String userId, Pageable pageable) {
        return ledger.findByUserIdOrderByCreatedAtDesc(userId, pageable);
    }

    /** Replays the ledger and compares it with the projection (event-sourcing consistency check). */
    @Transactional(readOnly = true)
    public Map<String, Object> verify(String userId) {
        long replayed = ledger.sumByUser(userId);
        int projected = balance(userId);
        return Map.of("userId", userId, "projectedBalance", projected, "replayedBalance", replayed,
                "consistent", replayed == projected);
    }

    @Transactional(readOnly = true)
    public Map<String, Long> stats() {
        ZoneId tr = ZoneId.of("Europe/Istanbul");
        Instant today = LocalDate.now(tr).atStartOfDay(tr).toInstant();
        Map<String, Long> m = new LinkedHashMap<>();
        m.put("issuedToday", ledger.issuedSince(today));
        m.put("spentToday", ledger.spentSince(today));
        m.put("totalBalance", wallets.totalBalance());
        m.put("wallets", wallets.count());
        return m;
    }
}
