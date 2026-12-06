package com.quizverse.payment.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quizverse.chassis.security.CurrentUser;
import com.quizverse.chassis.web.ApiException;
import com.quizverse.payment.app.PaymentProvider;
import com.quizverse.payment.app.PaymentService;
import com.quizverse.payment.domain.CreditPackage;
import com.quizverse.payment.domain.Payment;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService service;
    private final ObjectMapper mapper;
    private final String webhookSecret;

    public PaymentController(PaymentService service, ObjectMapper mapper,
                             @Value("${payment.webhook-secret}") String webhookSecret) {
        this.service = service;
        this.mapper = mapper;
        this.webhookSecret = webhookSecret;
    }

    public record CheckoutRequest(@NotBlank String packageId) { }

    public record PayRequest(@NotBlank @Pattern(regexp = "^[0-9 ]{13,23}$") String cardNumber,
                             @Min(1) @Max(12) int expMonth, @Min(2024) @Max(2100) int expYear,
                             @NotBlank @Pattern(regexp = "^\\d{3,4}$") String cvc,
                             @NotBlank @Size(max = 80) String holder) { }

    public record PaymentView(UUID id, String packageId, String packageName, int credits, int amountCents,
                              String currency, String status, String cardLast4, String failureReason,
                              Instant createdAt, Instant completedAt, String userId) {
        static PaymentView of(Payment p) {
            return new PaymentView(p.getId(), p.getPackageId(), p.getPackageName(), p.getCredits(), p.getAmountCents(),
                    p.getCurrency(), p.getStatus().name(), p.getCardLast4(), p.getFailureReason(), p.getCreatedAt(),
                    p.getCompletedAt(), p.getUserId());
        }
    }

    @GetMapping("/packages")
    public List<CreditPackage> packages() {
        return service.activePackages();
    }

    @PostMapping("/checkout")
    public PaymentView checkout(@Valid @RequestBody CheckoutRequest req,
                                @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        return PaymentView.of(service.checkout(CurrentUser.id(), req.packageId(), key));
    }

    @PostMapping("/{id}/pay")
    public PaymentView pay(@PathVariable UUID id, @Valid @RequestBody PayRequest req) {
        return PaymentView.of(service.pay(id, CurrentUser.id(),
                new PaymentProvider.Card(req.cardNumber(), req.expMonth(), req.expYear(), req.cvc(), req.holder())));
    }

    @GetMapping("/me")
    public Page<PaymentView> mine(@RequestParam(defaultValue = "0") int page) {
        return service.mine(CurrentUser.id(), PageRequest.of(page, 20)).map(PaymentView::of);
    }

    /**
     * Provider webhook. Authenticated by an HMAC-SHA256 signature of the raw body (header X-Signature),
     * compared in constant time — no bearer token, as the caller is the provider.
     */
    @PostMapping("/webhook/{provider}")
    public Map<String, Object> webhook(@PathVariable String provider, @RequestBody String body,
                                       @RequestHeader(value = "X-Signature", required = false) String signature) throws Exception {
        if (signature == null || !MessageDigest.isEqual(hmac(body).getBytes(StandardCharsets.UTF_8),
                signature.toLowerCase().getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "BAD_SIGNATURE", "Invalid signature");
        }
        JsonNode n = mapper.readTree(body);
        service.onWebhook(UUID.fromString(n.path("paymentId").asText()), "succeeded".equals(n.path("status").asText()),
                n.path("providerRef").asText(null), n.path("reason").asText(null));
        return Map.of("received", true);
    }

    String hmac(String body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    }

    // ---------------- admin ----------------

    @GetMapping("/admin")
    public Page<PaymentView> all(@RequestParam(defaultValue = "0") int page) {
        return service.all(PageRequest.of(page, 30)).map(PaymentView::of);
    }

    @GetMapping("/admin/packages")
    public List<CreditPackage> allPackages() {
        return service.allPackages();
    }

    @PutMapping("/admin/packages/{id}")
    public CreditPackage savePackage(@PathVariable String id, @RequestBody CreditPackage pkg) {
        pkg.setId(id);
        return service.savePackage(pkg);
    }

    @GetMapping("/admin/stats")
    public Map<String, Long> stats() {
        return service.stats();
    }
}
