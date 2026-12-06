package com.quizverse.wallet.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Wallet invariant: balance >= 0 (also a DB CHECK constraint and an OCL invariant in the report).
 * Boundary value analysis on balance + delta around 0.
 */
@DisplayName("Wallet balance invariant")
class WalletTest {

    @ParameterizedTest(name = "balance {0}, delta {1} -> allowed={2}")
    @CsvSource({
            "3,  -2, true",    // inside
            "3,  -3, true",    // boundary: balance becomes exactly 0
            "3,  -4, false",   // boundary + 1: would go to -1
            "0,   0, true",
            "0,  -1, false",
            "0,   5, true",    // purchase / reward
            "10, -10, true"
    })
    void canApply(int balance, int delta, boolean allowed) {
        assertEquals(allowed, Wallet.withBalance("u", balance).canApply(delta));
    }

    @Test
    @DisplayName("Debit down to exactly 0 succeeds and stamps updatedAt")
    void debitToZero() {
        Wallet w = Wallet.withBalance("u", 3);
        w.apply(-3);
        assertEquals(0, w.getBalance());
        assertNotNull(w.getUpdatedAt());
    }

    @Test
    @DisplayName("Overdraft is rejected and the balance stays unchanged")
    void overdraftRejected() {
        Wallet w = Wallet.withBalance("u", 1);
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> w.apply(-2));
        assertEquals("Insufficient credits", e.getMessage());
        assertEquals(1, w.getBalance());
    }

    @Test
    @DisplayName("Ledger entry is an immutable record of one movement")
    void ledgerEntry() {
        LedgerEntry e = new LedgerEntry("u", -2, LedgerEntry.Type.QUIZ_DEBIT, "attempt-1", "debit:attempt-1", 1,
                "Quiz: Genel Kültür", null);
        assertNotNull(e.getId());
        assertEquals(-2, e.getDelta());
        assertEquals(LedgerEntry.Type.QUIZ_DEBIT, e.getType());
        assertEquals("debit:attempt-1", e.getIdempotencyKey());
        assertEquals(1, e.getBalanceAfter());
        assertTrue(e.getCreatedAt() != null);
    }
}
