package com.quizverse.payment.app;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MockPaymentProviderTest {

    private final MockPaymentProvider provider = new MockPaymentProvider();

    private PaymentProvider.ChargeResult charge(String card) {
        return provider.charge("p1", 1990, "TRY", new PaymentProvider.Card(card, 12, 2099, "123", "TEST"));
    }

    @Test
    void testCards() {
        assertThat(charge("4242 4242 4242 4242").success()).isTrue();
        assertThat(charge("4000 0000 0000 0002").failureReason()).isEqualTo("CARD_DECLINED");
        assertThat(charge("4000 0000 0000 9995").failureReason()).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(charge("1234 5678 9012 3456").failureReason()).isEqualTo("INVALID_CARD_NUMBER");
    }

    @Test
    void expiredCardIsRejected() {
        var r = provider.charge("p1", 1990, "TRY", new PaymentProvider.Card("4242424242424242", 1, 2020, "123", "T"));
        assertThat(r.failureReason()).isEqualTo("CARD_EXPIRED");
    }

    @Test
    void last4OnlyIsExposed() {
        assertThat(new PaymentProvider.Card("4242 4242 4242 4242", 1, 2030, "123", "T").last4()).isEqualTo("4242");
    }
}
