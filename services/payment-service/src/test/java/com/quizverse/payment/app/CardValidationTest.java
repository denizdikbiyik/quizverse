package com.quizverse.payment.app;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Black-box tests of the card checks (report: equivalence classes, boundary values and the decision table
 * "card number valid? / CVC valid? / not expired? / test card?" -> result).
 */
@DisplayName("Card validation (mock payment provider)")
class CardValidationTest {

    private final MockPaymentProvider provider = new MockPaymentProvider();
    private static final YearMonth NOW = YearMonth.now();

    private String reason(String number, int month, int year, String cvc) {
        PaymentProvider.ChargeResult r = provider.charge("p1", 4999, "TRY", new PaymentProvider.Card(number, month, year, cvc, "TEST"));
        return r.success() ? "OK" : r.failureReason();
    }

    @ParameterizedTest(name = "[{index}] {0} -> {1}")
    @CsvSource({
            // valid class: 13..19 digits and Luhn ok
            "4242424242424242,    OK",
            "'4242 4242 4242 4242', OK",                 // spaces are ignored
            "4222222222222,       OK",                   // 13 digits, lower boundary, Luhn ok
            "4000000000000000006, OK",                   // 19 digits, upper boundary, Luhn ok
            // invalid classes
            "424242424242,        INVALID_CARD_NUMBER",  // 12 digits (lower boundary - 1)
            "40000000000000000006, INVALID_CARD_NUMBER", // 20 digits (upper boundary + 1)
            "4242424242424241,    INVALID_CARD_NUMBER",  // Luhn check digit wrong
            // special test cards
            "4000000000000002,    CARD_DECLINED",
            "4000000000009995,    INSUFFICIENT_FUNDS"
    })
    @DisplayName("Card number equivalence classes and length boundaries")
    void cardNumber(String number, String expected) {
        assertEquals(expected, reason(number, 12, NOW.getYear() + 2, "123"));
    }

    @ParameterizedTest(name = "CVC {0} -> {1}")
    @CsvSource({ "12, INVALID_CVC", "123, OK", "1234, OK", "12345, INVALID_CVC", "12a, INVALID_CVC" })
    @DisplayName("CVC length boundaries (3-4 digits)")
    void cvc(String cvc, String expected) {
        assertEquals(expected, reason("4242424242424242", 12, NOW.getYear() + 2, cvc));
    }

    @Test
    @DisplayName("Expiry boundary: the current month is still valid, the previous month is expired")
    void expiryBoundary() {
        YearMonth prev = NOW.minusMonths(1);
        assertEquals("OK", reason("4242424242424242", NOW.getMonthValue(), NOW.getYear(), "123"));
        assertEquals("CARD_EXPIRED", reason("4242424242424242", prev.getMonthValue(), prev.getYear(), "123"));
    }

    @Test
    @DisplayName("Month 13 is an invalid expiry, not a crash")
    void invalidMonth() {
        assertEquals("INVALID_EXPIRY", reason("4242424242424242", 13, NOW.getYear() + 1, "123"));
    }

    @Test
    @DisplayName("Decision table: the first failing rule wins (number before CVC before expiry)")
    void ruleOrder() {
        assertEquals("INVALID_CARD_NUMBER", reason("1111", 1, 2000, "x"));
        assertEquals("INVALID_CVC", reason("4242424242424242", 1, 2000, "x"));
        assertEquals("CARD_EXPIRED", reason("4242424242424242", 1, 2000, "123"));
    }

    @Test
    @DisplayName("Luhn algorithm (white box: both branches of the doubling step)")
    void luhn() {
        assertTrue(MockPaymentProvider.luhn("79927398713"));
        assertFalse(MockPaymentProvider.luhn("79927398710"));
        assertTrue(MockPaymentProvider.luhn("0"));
    }

    @Test
    @DisplayName("Success carries a provider reference, failure does not")
    void providerRef() {
        PaymentProvider.ChargeResult ok = provider.charge("p", 1, "TRY", new PaymentProvider.Card("4242424242424242", 12, NOW.getYear() + 1, "123", "T"));
        assertTrue(ok.providerRef().startsWith("mock_"));
        PaymentProvider.ChargeResult no = provider.charge("p", 1, "TRY", new PaymentProvider.Card("4000000000000002", 12, NOW.getYear() + 1, "123", "T"));
        assertNull(no.providerRef());
    }
}
