package com.quizverse.user.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertIterableEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("User profile")
class UserProfileTest {

    static Set<String> tags(int n) {
        return IntStream.rangeClosed(1, n).mapToObj(i -> "tag" + i).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    @Test
    @DisplayName("Register: profile starts not onboarded and not banned")
    void register() {
        UserProfile p = UserProfile.register("kc-1", "deniz@quizverse.dev", "Deniz");
        assertEquals("Deniz", p.getDisplayName());
        assertFalse(p.isOnboarded());
        assertFalse(p.isBanned());
        assertEquals(p.getCreatedAt(), p.getLastSeenAt());
    }

    @ParameterizedTest(name = "display name ''{0}'' -> default name")
    @ValueSource(strings = { "", "   " })
    void blankNameGetsDefault(String name) {
        assertEquals("Oyuncu", UserProfile.register("kc-1", "a@b.c", name).getDisplayName());
        assertEquals("Oyuncu", UserProfile.register("kc-2", "a@b.c", null).getDisplayName());
    }

    @Test
    @DisplayName("Interests are trimmed, lower-cased, de-duplicated; blanks are dropped")
    void interestsNormalized() {
        UserProfile p = UserProfile.register("kc-1", "a@b.c", "A");
        p.changeInterests(new LinkedHashSet<>(List.of(" Tarih ", "tarih", "BILIM", "  ")));
        assertIterableEquals(List.of("tarih", "bilim"), p.getInterests());
        assertTrue(p.isOnboarded());
    }

    @Test
    @DisplayName("Boundary: 15 interests allowed, 16 rejected (and the old list is kept)")
    void interestLimit() {
        UserProfile p = UserProfile.register("kc-1", "a@b.c", "A");
        p.changeInterests(tags(UserProfile.MAX_INTERESTS));
        assertEquals(15, p.getInterests().size());
        assertThrows(IllegalStateException.class, () -> p.changeInterests(tags(16)));
        assertEquals(15, p.getInterests().size());
    }

    @Test
    @DisplayName("Empty interest list is valid and still completes onboarding")
    void emptyInterests() {
        UserProfile p = UserProfile.register("kc-1", "a@b.c", "A");
        p.changeInterests(Set.of());
        assertTrue(p.getInterests().isEmpty());
        assertTrue(p.isOnboarded());
    }

    @Test
    void renameTrims() {
        UserProfile p = UserProfile.register("kc-1", "a@b.c", "A");
        p.rename("  Deniz D.  ");
        assertEquals("Deniz D.", p.getDisplayName());
    }

    @Test
    void banAndUnban() {
        UserProfile p = UserProfile.register("kc-1", "a@b.c", "A");
        p.ban();
        assertTrue(p.isBanned());
        p.unban();
        assertFalse(p.isBanned());
    }
}
