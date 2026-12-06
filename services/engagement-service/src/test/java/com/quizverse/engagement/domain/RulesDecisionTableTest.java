package com.quizverse.engagement.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Engagement rules as decision tables (report: "SPEEDY" and "PERFECT" decision tables, streak boundaries).
 */
@DisplayName("Engagement rules — decision tables and boundaries")
class RulesDecisionTableTest {

    /**
     * SPEEDY = success ratio >= 80 % AND time <= half of the duration (and a positive duration / max score).
     * Columns: score, maxScore, timeTaken, duration, expected.
     */
    @ParameterizedTest(name = "R{index}: score {0}/{1}, {2}s of {3}s -> SPEEDY={4}")
    @CsvSource({
            "80, 100, 150, 300, true",    // both conditions exactly on the boundary
            "79, 100, 150, 300, false",   // ratio just below 80 %
            "80, 100, 151, 300, false",   // time just over half
            "100, 100, 10, 300, true",
            "50, 100, 10, 300, false",
            "80, 100, 150, 0,  false",    // no duration -> never speedy
            "0,  0,   10, 300, false"     // empty quiz (max 0) -> never speedy
    })
    void speedy(double score, double max, int time, int duration, boolean expected) {
        List<Rules.Badge> b = Rules.badgesForCompletion(1, 1, score, max, time, duration, false);
        assertEquals(expected, b.contains(Rules.Badge.SPEEDY));
    }

    /** PERFECT = full score AND no answer waiting for manual grading AND max score > 0. */
    @ParameterizedTest(name = "R{index}: score {0}/{1}, pending={2} -> PERFECT={3}")
    @CsvSource({
            "60, 60, false, true",
            "59.99, 60, false, false",
            "60, 60, true,  false",
            "0,  0,  false, false"
    })
    void perfect(double score, double max, boolean pending, boolean expected) {
        assertEquals(expected, Rules.badgesForCompletion(1, 1, score, max, 999, 1000, pending).contains(Rules.Badge.PERFECT));
    }

    @ParameterizedTest(name = "{0} completed -> FIRST={1}, QUIZ_3={2}, QUIZ_5={3}")
    @CsvSource({
            "0, false, false, false",
            "1, true,  false, false",
            "2, true,  false, false",
            "3, true,  true,  false",
            "4, true,  true,  false",
            "5, true,  true,  true"
    })
    void countBadges(int completed, boolean first, boolean q3, boolean q5) {
        List<Rules.Badge> b = Rules.badgesForCompletion(completed, 0, 0, 10, 999, 1000, false);
        assertEquals(first, b.contains(Rules.Badge.FIRST_QUIZ));
        assertEquals(q3, b.contains(Rules.Badge.QUIZ_3));
        assertEquals(q5, b.contains(Rules.Badge.QUIZ_5));
    }

    @ParameterizedTest(name = "streak {0} -> STREAK_3={1}, STREAK_7={2}")
    @CsvSource({ "2, false, false", "3, true, false", "6, true, false", "7, true, true" })
    void streakBadges(int streak, boolean s3, boolean s7) {
        List<Rules.Badge> b = Rules.badgesForCompletion(1, streak, 0, 10, 999, 1000, false);
        assertEquals(s3, b.contains(Rules.Badge.STREAK_3));
        assertEquals(s7, b.contains(Rules.Badge.STREAK_7));
    }

    @Test
    @DisplayName("Streak continues across a month and a leap-day boundary")
    void calendarBoundaries() {
        Rules.Streak s = new Rules.Streak(1, 1, LocalDate.of(2028, 2, 28));
        s = Rules.onActivity(s, LocalDate.of(2028, 2, 29));
        s = Rules.onActivity(s, LocalDate.of(2028, 3, 1));
        assertEquals(3, s.current());
        Rules.Streak y = Rules.onActivity(new Rules.Streak(5, 5, LocalDate.of(2026, 12, 31)), LocalDate.of(2027, 1, 1));
        assertEquals(6, y.current());
    }

    @Test
    @DisplayName("An out-of-order (older) event does not change the streak")
    void olderEventIgnored() {
        Rules.Streak s = new Rules.Streak(3, 5, LocalDate.of(2026, 12, 4));
        assertSame(s, Rules.onActivity(s, LocalDate.of(2026, 12, 2)));
    }

    @Test
    @DisplayName("Longest streak never decreases after a reset")
    void longestIsKept() {
        Rules.Streak s = Rules.onActivity(new Rules.Streak(6, 6, LocalDate.of(2026, 12, 1)), LocalDate.of(2026, 12, 10));
        assertEquals(1, s.current());
        assertEquals(6, s.longest());
    }

    @ParameterizedTest(name = "last active {0} days ago -> visible {1}")
    @CsvSource({ "0, 4", "1, 4", "2, 0", "30, 0" })
    void visibleStreak(int daysAgo, int visible) {
        LocalDate today = LocalDate.of(2026, 12, 6);
        assertEquals(visible, Rules.visibleStreak(new Rules.Streak(4, 4, today.minusDays(daysAgo)), today));
    }

    @Test
    void neverActiveMeansZero() {
        assertEquals(0, Rules.visibleStreak(new Rules.Streak(0, 0, null), LocalDate.of(2026, 12, 6)));
        assertFalse(Rules.badgesForReward(2).contains(Rules.Badge.CHAMPION));
        assertTrue(Rules.badgesForReward(1).contains(Rules.Badge.CHAMPION));
    }
}
