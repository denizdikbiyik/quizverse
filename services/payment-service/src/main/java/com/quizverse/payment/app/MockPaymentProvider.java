package com.quizverse.payment.app;

import org.springframework.stereotype.Component;

import java.time.YearMonth;
import java.util.UUID;

/**
 * Simulated provider. Test cards (any future expiry, any 3-digit CVC):
 * 4242 4242 4242 4242 -> success, 4000 0000 0000 0002 -> declined, 4000 0000 0000 9995 -> insufficient funds.
 * Card data is never persisted (only the last 4 digits).
 */
@Component
public class MockPaymentProvider implements PaymentProvider {

    @Override
    public String name() {
        return "mock";
    }

    @Override
    public ChargeResult charge(String paymentId, int amountCents, String currency, Card card) {
        String digits = card.number().replaceAll("\\D", "");
        if (digits.length() < 13 || digits.length() > 19 || !luhn(digits)) {
            return new ChargeResult(false, null, "INVALID_CARD_NUMBER");
        }
        if (card.cvc() == null || !card.cvc().matches("^\\d{3,4}$")) {
            return new ChargeResult(false, null, "INVALID_CVC");
        }
        try {
            if (YearMonth.of(card.expYear(), card.expMonth()).isBefore(YearMonth.now())) {
                return new ChargeResult(false, null, "CARD_EXPIRED");
            }
        } catch (Exception e) {
            return new ChargeResult(false, null, "INVALID_EXPIRY");
        }
        return switch (digits) {
            case "4000000000000002" -> new ChargeResult(false, null, "CARD_DECLINED");
            case "4000000000009995" -> new ChargeResult(false, null, "INSUFFICIENT_FUNDS");
            default -> new ChargeResult(true, "mock_" + UUID.randomUUID(), null);
        };
    }

    static boolean luhn(String digits) {
        int sum = 0;
        boolean alt = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int n = digits.charAt(i) - '0';
            if (alt) {
                n *= 2;
                if (n > 9) n -= 9;
            }
            sum += n;
            alt = !alt;
        }
        return sum % 10 == 0;
    }
}
