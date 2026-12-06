package com.quizverse.payment.app;

import com.quizverse.chassis.events.DomainEventPublisher;
import com.quizverse.chassis.events.Topics;
import com.quizverse.chassis.web.ApiException;
import com.quizverse.payment.domain.CreditPackage;
import com.quizverse.payment.domain.CreditPackageRepository;
import com.quizverse.payment.domain.Payment;
import com.quizverse.payment.domain.PaymentRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PaymentService {

    private final PaymentRepository payments;
    private final CreditPackageRepository packages;
    private final PaymentProvider provider;
    private final DomainEventPublisher events;
    private final TransactionTemplate tx;

    public PaymentService(PaymentRepository payments, CreditPackageRepository packages, PaymentProvider provider,
                          DomainEventPublisher events, TransactionTemplate tx) {
        this.payments = payments;
        this.packages = packages;
        this.provider = provider;
        this.events = events;
        this.tx = tx;
    }

    public List<CreditPackage> activePackages() {
        return packages.findByActiveTrueOrderBySortOrder();
    }

    /** Idempotent checkout: the same Idempotency-Key always returns the same payment (no double purchase). */
    public Payment checkout(String userId, String packageId, String idempotencyKey) {
        if (idempotencyKey == null || !idempotencyKey.matches("^[A-Za-z0-9_-]{8,100}$")) {
            throw ApiException.badRequest("IDEMPOTENCY_KEY_REQUIRED", "Geçerli bir Idempotency-Key başlığı gerekli");
        }
        return payments.findByUserIdAndIdempotencyKey(userId, idempotencyKey).orElseGet(() -> {
            CreditPackage pkg = packages.findById(packageId).filter(CreditPackage::isActive)
                    .orElseThrow(() -> ApiException.notFound("Package"));
            try {
                return tx.execute(s -> payments.saveAndFlush(Payment.checkout(userId, pkg, provider.name(), idempotencyKey)));
            } catch (DataIntegrityViolationException race) {
                return payments.findByUserIdAndIdempotencyKey(userId, idempotencyKey).orElseThrow();
            }
        });
    }

    @Transactional
    public Payment pay(UUID paymentId, String userId, PaymentProvider.Card card) {
        Payment p = payments.findById(paymentId).filter(x -> x.getUserId().equals(userId))
                .orElseThrow(() -> ApiException.notFound("Payment"));
        if (p.getStatus() != Payment.Status.PENDING) {
            return p; // idempotent: already processed
        }
        PaymentProvider.ChargeResult r = provider.charge(p.getId().toString(), p.getAmountCents(), p.getCurrency(), card);
        complete(p, r.success(), r.providerRef(), r.failureReason(), card.last4());
        return p;
    }

    /** Asynchronous confirmation from a provider webhook (signature already verified). */
    @Transactional
    public void onWebhook(UUID paymentId, boolean success, String providerRef, String reason) {
        Payment p = payments.findById(paymentId).orElseThrow(() -> ApiException.notFound("Payment"));
        if (p.getStatus() == Payment.Status.PENDING) {
            complete(p, success, providerRef, reason, null);
        }
    }

    private void complete(Payment p, boolean success, String ref, String reason, String last4) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("paymentId", p.getId().toString());
        payload.put("userId", p.getUserId());
        payload.put("packageId", p.getPackageId());
        payload.put("packageName", p.getPackageName());
        payload.put("credits", p.getCredits());
        payload.put("amountCents", p.getAmountCents());
        payload.put("currency", p.getCurrency());
        if (success) {
            p.succeed(ref, last4);
            events.publish(Topics.PAYMENT_EVENTS, "PaymentSucceeded", "Payment", p.getId().toString(), payload);
        } else {
            p.fail(reason, last4);
            payload.put("reason", reason);
            events.publish(Topics.PAYMENT_EVENTS, "PaymentFailed", "Payment", p.getId().toString(), payload);
        }
    }

    @Transactional(readOnly = true)
    public Page<Payment> mine(String userId, Pageable pageable) {
        return payments.findByUserIdOrderByCreatedAtDesc(userId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Payment> all(Pageable pageable) {
        return payments.findAllByOrderByCreatedAtDesc(pageable);
    }

    @Transactional
    public CreditPackage savePackage(CreditPackage pkg) {
        if (pkg.getPriceCents() <= 0 || pkg.getCredits() <= 0 || pkg.getBonusCredits() < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PACKAGE", "Geçersiz paket değerleri");
        }
        return packages.save(pkg);
    }

    @Transactional(readOnly = true)
    public List<CreditPackage> allPackages() {
        return packages.findAllByOrderBySortOrder();
    }

    @Transactional(readOnly = true)
    public Map<String, Long> stats() {
        ZoneId tr = ZoneId.of("Europe/Istanbul");
        Instant today = LocalDate.now(tr).atStartOfDay(tr).toInstant();
        Map<String, Long> m = new LinkedHashMap<>();
        m.put("revenueTodayCents", payments.revenueSince(today));
        m.put("succeededToday", payments.countByStatusAndCreatedAtAfter(Payment.Status.SUCCEEDED, today));
        m.put("failedToday", payments.countByStatusAndCreatedAtAfter(Payment.Status.FAILED, today));
        return m;
    }
}
