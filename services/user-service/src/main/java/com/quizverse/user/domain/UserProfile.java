package com.quizverse.user.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

/** User profile aggregate. Identity (password, MFA) lives in Keycloak; this service owns the profile. */
@Entity
@Table(name = "user_profile")
public class UserProfile {

    public static final int MAX_INTERESTS = 15;

    @Id
    private String id;
    private String email;
    @Column(name = "display_name")
    private String displayName;
    private boolean onboarded;
    private boolean banned;
    @Column(name = "created_at")
    private Instant createdAt;
    @Column(name = "last_seen_at")
    private Instant lastSeenAt;
    @Version
    private long version;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_interest", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "tag")
    private Set<String> interests = new LinkedHashSet<>();

    protected UserProfile() {
    }

    public static UserProfile register(String id, String email, String displayName) {
        UserProfile p = new UserProfile();
        p.id = id;
        p.email = email;
        p.displayName = displayName == null || displayName.isBlank() ? "Oyuncu" : displayName;
        p.createdAt = Instant.now();
        p.lastSeenAt = p.createdAt;
        return p;
    }

    public void changeInterests(Set<String> tags) {
        if (tags.size() > MAX_INTERESTS) {
            throw new IllegalStateException("Too many interests");
        }
        interests.clear();
        tags.stream().map(t -> t.trim().toLowerCase()).filter(t -> !t.isBlank()).forEach(interests::add);
        onboarded = true;
    }

    public void rename(String newName) {
        this.displayName = newName.trim();
    }

    public void touch() {
        this.lastSeenAt = Instant.now();
    }

    public void ban() {
        this.banned = true;
    }

    public void unban() {
        this.banned = false;
    }

    public String getId() { return id; }
    public String getEmail() { return email; }
    public String getDisplayName() { return displayName; }
    public boolean isOnboarded() { return onboarded; }
    public boolean isBanned() { return banned; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getLastSeenAt() { return lastSeenAt; }
    public Set<String> getInterests() { return interests; }
}
