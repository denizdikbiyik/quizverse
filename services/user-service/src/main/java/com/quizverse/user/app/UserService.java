package com.quizverse.user.app;

import com.quizverse.chassis.events.DomainEventPublisher;
import com.quizverse.chassis.events.Topics;
import com.quizverse.chassis.web.ApiException;
import com.quizverse.user.domain.UserProfile;
import com.quizverse.user.domain.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
public class UserService {

    private static final String AGG = "User";
    private final UserRepository users;
    private final DomainEventPublisher events;
    private final KeycloakAdminClient keycloak;

    public UserService(UserRepository users, DomainEventPublisher events, KeycloakAdminClient keycloak) {
        this.users = users;
        this.events = events;
        this.keycloak = keycloak;
    }

    /**
     * Just-in-time provisioning: the first authenticated call creates the profile and emits UserRegistered,
     * which triggers the 3-credit welcome bonus (choreography saga) and the welcome e-mail.
     */
    @Transactional
    public UserProfile getOrProvision(String id, String email, String name) {
        Optional<UserProfile> existing = users.findById(id);
        if (existing.isPresent()) {
            UserProfile p = existing.get();
            p.touch();
            return p;
        }
        UserProfile p = users.saveAndFlush(UserProfile.register(id, email, name));
        events.publish(Topics.USER_EVENTS, "UserRegistered", AGG, id,
                Map.of("userId", id, "email", email == null ? "" : email, "displayName", p.getDisplayName(),
                        "registeredAt", p.getCreatedAt().toString()));
        return p;
    }

    @Transactional
    public UserProfile changeInterests(String id, Set<String> tags) {
        UserProfile p = find(id);
        try {
            p.changeInterests(tags);
        } catch (IllegalStateException e) {
            throw ApiException.badRequest("TOO_MANY_INTERESTS", "En fazla " + UserProfile.MAX_INTERESTS + " ilgi alanı seçilebilir");
        }
        events.publish(Topics.USER_EVENTS, "UserInterestsChanged", AGG, id,
                Map.of("userId", id, "interests", List.copyOf(p.getInterests())));
        return p;
    }

    @Transactional
    public UserProfile rename(String id, String displayName) {
        UserProfile p = find(id);
        p.rename(displayName);
        events.publish(Topics.USER_EVENTS, "UserProfileUpdated", AGG, id,
                Map.of("userId", id, "displayName", p.getDisplayName()));
        return p;
    }

    @Transactional
    public UserProfile setBanned(String id, boolean banned) {
        UserProfile p = find(id);
        keycloak.setEnabled(id, !banned); // remote call first: if Keycloak is down nothing changes locally
        if (banned) {
            p.ban();
        } else {
            p.unban();
        }
        events.publish(Topics.USER_EVENTS, banned ? "UserBanned" : "UserUnbanned", AGG, id, Map.of("userId", id));
        return p;
    }

    @Transactional(readOnly = true)
    public UserProfile find(String id) {
        return users.findById(id).orElseThrow(() -> ApiException.notFound("User"));
    }

    @Transactional(readOnly = true)
    public Page<UserProfile> search(String q, Pageable pageable) {
        return q == null || q.isBlank() ? users.findAll(pageable) : users.search(q.trim(), pageable);
    }

    @Transactional(readOnly = true)
    public Map<String, Long> stats() {
        Instant startOfDay = LocalDate.now(ZoneId.of("Europe/Istanbul")).atStartOfDay(ZoneId.of("Europe/Istanbul")).toInstant();
        return Map.of("total", users.count(), "registeredToday", users.countByCreatedAtAfter(startOfDay));
    }
}
