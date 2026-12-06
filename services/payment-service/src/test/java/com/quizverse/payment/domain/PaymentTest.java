package com.quizverse.payment.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Payment aggregate: PENDING -> SUCCEEDED | FAILED, and the amount always comes from the package. */
@DisplayName("Payment aggregate")
class PaymentTest {

    static CreditPackage pkg() {
        CreditPackage p = new CreditPackage();
        p.setId("pkg-10");
        p.setName("10 Kredi");
        p.setCredits(10);
        p.setBonusCredits(2);
        p.setPriceCents(4999);
        return p;
    }

    @Test
    @DisplayName("Checkout copies price and total credits (incl. bonus) from the server-side package")
    void checkoutUsesPackage() {
        Payment p = Payment.checkout("u", pkg(), "mock", "key-1");
        assertEquals(Payment.Status.PENDING, p.getStatus());
        assertEquals(12, p.getCredits());
        assertEquals(4999, p.getAmountCents());
        assertEquals("TRY", p.getCurrency());
        assertEquals("key-1", p.getIdempotencyKey());
        assertNull(p.getCompletedAt());
    }

    @Test
    void succeed() {
        Payment p = Payment.checkout("u", pkg(), "mock", null);
        p.succeed("mock_1", "4242");
        assertEquals(Payment.Status.SUCCEEDED, p.getStatus());
        assertEquals("4242", p.getCardLast4());
        assertNotNull(p.getCompletedAt());
    }

    @Test
    void fail() {
        Payment p = Payment.checkout("u", pkg(), "mock", null);
        p.fail("CARD_DECLINED", "0002");
        assertEquals(Payment.Status.FAILED, p.getStatus());
        assertEquals("CARD_DECLINED", p.getFailureReason());
    }

    @Test
    @DisplayName("A completed payment cannot be paid again (no double credit)")
    void cannotCompleteTwice() {
        Payment p = Payment.checkout("u", pkg(), "mock", null);
        p.succeed("mock_1", "4242");
        assertThrows(IllegalStateException.class, () -> p.succeed("mock_2", "4242"));
        assertThrows(IllegalStateException.class, () -> p.fail("LATE", "4242"));
    }

    @Test
    @DisplayName("A failed payment cannot turn into a success")
    void failedIsFinal() {
        Payment p = Payment.checkout("u", pkg(), "mock", null);
        p.fail("CARD_DECLINED", "0002");
        assertThrows(IllegalStateException.class, () -> p.succeed("mock_1", "0002"));
    }
}
