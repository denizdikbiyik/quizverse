package com.quizverse.payment.app;

/**
 * Port to an external payment provider (hexagonal architecture). The mock adapter is used for the course
 * project; a Stripe / iyzico adapter would implement the same interface (tokenized card, webhooks).
 */
public interface PaymentProvider {

    record Card(String number, int expMonth, int expYear, String cvc, String holder) {
        public String last4() {
            String digits = number.replaceAll("\\D", "");
            return digits.length() >= 4 ? digits.substring(digits.length() - 4) : digits;
        }
    }

    record ChargeResult(boolean success, String providerRef, String failureReason) { }

    String name();

    ChargeResult charge(String paymentId, int amountCents, String currency, Card card);
}
