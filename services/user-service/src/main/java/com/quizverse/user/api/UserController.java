package com.quizverse.user.api;

import com.quizverse.chassis.security.CurrentUser;
import com.quizverse.user.app.UserService;
import com.quizverse.user.domain.UserProfile;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService service;

    public UserController(UserService service) {
        this.service = service;
    }

    public record UserView(String id, String email, String displayName, List<String> interests,
                           boolean onboarded, boolean banned, Instant createdAt, Instant lastSeenAt) {
        static UserView of(UserProfile p) {
            return new UserView(p.getId(), p.getEmail(), p.getDisplayName(), List.copyOf(p.getInterests()),
                    p.isOnboarded(), p.isBanned(), p.getCreatedAt(), p.getLastSeenAt());
        }
    }

    public record InterestsRequest(@NotNull @Size(max = 15)
                                   Set<@Pattern(regexp = "^[a-z0-9çğıöşü-]{2,30}$") String> interests) {
    }

    public record RenameRequest(@NotBlank @Size(min = 2, max = 40) String displayName) {
    }

    @GetMapping("/me")
    public UserView me() {
        try {
            return UserView.of(service.getOrProvision(CurrentUser.id(), CurrentUser.email(), CurrentUser.displayName()));
        } catch (DataIntegrityViolationException race) {
            // two first-calls raced; the other one created the profile
            return UserView.of(service.find(CurrentUser.id()));
        }
    }

    @PutMapping("/me/interests")
    public UserView interests(@Valid @RequestBody InterestsRequest req) {
        return UserView.of(service.changeInterests(CurrentUser.id(), req.interests()));
    }

    @PutMapping("/me")
    public UserView rename(@Valid @RequestBody RenameRequest req) {
        return UserView.of(service.rename(CurrentUser.id(), req.displayName()));
    }

    // ---------------- admin ----------------

    @GetMapping("/admin")
    public Page<UserView> list(@RequestParam(required = false) String q,
                               @RequestParam(defaultValue = "0") int page,
                               @RequestParam(defaultValue = "20") int size) {
        return service.search(q, PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "createdAt")))
                .map(UserView::of);
    }

    @GetMapping("/admin/stats")
    public Map<String, Long> stats() {
        return service.stats();
    }

    @GetMapping("/admin/{id}")
    public UserView get(@PathVariable String id) {
        return UserView.of(service.find(id));
    }

    @PostMapping("/admin/{id}/ban")
    public UserView ban(@PathVariable String id) {
        return UserView.of(service.setBanned(id, true));
    }

    @PostMapping("/admin/{id}/unban")
    public UserView unban(@PathVariable String id) {
        return UserView.of(service.setBanned(id, false));
    }
}
