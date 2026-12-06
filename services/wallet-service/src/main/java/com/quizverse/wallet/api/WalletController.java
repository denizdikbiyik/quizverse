package com.quizverse.wallet.api;

import com.quizverse.chassis.security.CurrentUser;
import com.quizverse.wallet.app.WalletService;
import com.quizverse.wallet.domain.LedgerEntry;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/wallet")
public class WalletController {

    private final WalletService wallet;

    public WalletController(WalletService wallet) {
        this.wallet = wallet;
    }

    public record EntryView(UUID id, int delta, String type, String description, int balanceAfter, Instant createdAt) {
        static EntryView of(LedgerEntry e) {
            return new EntryView(e.getId(), e.getDelta(), e.getType().name(), e.getDescription(), e.getBalanceAfter(), e.getCreatedAt());
        }
    }

    public record AdjustRequest(@Min(-1000) @Max(1000) int delta, @NotBlank @Size(min = 3, max = 150) String reason) { }

    @GetMapping("/me")
    public Map<String, Object> me() {
        return Map.of("userId", CurrentUser.id(), "balance", wallet.balance(CurrentUser.id()));
    }

    @GetMapping("/me/transactions")
    public Page<EntryView> myTransactions(@RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size) {
        return wallet.transactions(CurrentUser.id(), PageRequest.of(page, Math.min(size, 50))).map(EntryView::of);
    }

    // ---------------- admin ----------------

    @GetMapping("/admin/users/{userId}")
    public Map<String, Object> user(@PathVariable String userId) {
        return Map.of("userId", userId, "balance", wallet.balance(userId),
                "transactions", wallet.transactions(userId, PageRequest.of(0, 50)).map(EntryView::of).getContent());
    }

    @PostMapping("/admin/users/{userId}/adjust")
    public Map<String, Object> adjust(@PathVariable String userId, @Valid @RequestBody AdjustRequest req) {
        wallet.adminAdjust(userId, req.delta(), req.reason(), CurrentUser.id());
        return Map.of("userId", userId, "balance", wallet.balance(userId));
    }

    @GetMapping("/admin/users/{userId}/verify")
    public Map<String, Object> verify(@PathVariable String userId) {
        return wallet.verify(userId);
    }

    @GetMapping("/admin/stats")
    public Map<String, Long> stats() {
        return wallet.stats();
    }
}
