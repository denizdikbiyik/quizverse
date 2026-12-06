package com.quizverse.engagement.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Pure engagement rules (streak arithmetic and badge conditions) — no I/O, fully unit tested. */
public final class Rules {

    /** Badge catalog. Titles/descriptions are localized in the apps by code. */
    public enum Badge {
        FIRST_QUIZ, QUIZ_3, QUIZ_5, PERFECT, SPEEDY, STREAK_3, STREAK_7, PODIUM, CHAMPION, SUPPORTER, CRITIC, WATCHDOG
    }

    public record Streak(int current, int longest, LocalDate lastActive) { }

    private Rules() {
    }

    /** Applies an activity on {@code day}: same day = unchanged, next day = +1, otherwise the streak restarts at 1. */
    public static Streak onActivity(Streak s, LocalDate day) {
        if (s.lastActive() != null && !day.isAfter(s.lastActive())) {
            return s; // same day (or an out-of-order older event)
        }
        int current = s.lastActive() != null && s.lastActive().plusDays(1).equals(day) ? s.current() + 1 : 1;
        return new Streak(current, Math.max(s.longest(), current), day);
    }

    /** The streak shown to the user: 0 if the last active day is older than yesterday. */
    public static int visibleStreak(Streak s, LocalDate today) {
        if (s.lastActive() == null) return 0;
        return s.lastActive().isBefore(today.minusDays(1)) ? 0 : s.current();
    }

    /** Badges earned by a completed attempt, given the user's updated counters. */
    public static List<Badge> badgesForCompletion(int completedCount, int currentStreak, double score, double maxScore,
                                                  int timeTakenSeconds, int durationSeconds, boolean pendingReview) {
        List<Badge> out = new ArrayList<>();
        if (completedCount >= 1) out.add(Badge.FIRST_QUIZ);
        if (completedCount >= 3) out.add(Badge.QUIZ_3);
        if (completedCount >= 5) out.add(Badge.QUIZ_5);
        if (!pendingReview && maxScore > 0 && score >= maxScore - 1e-9) out.add(Badge.PERFECT);
        if (durationSeconds > 0 && maxScore > 0 && score / maxScore >= 0.8 && timeTakenSeconds * 2 <= durationSeconds) {
            out.add(Badge.SPEEDY);
        }
        if (currentStreak >= 3) out.add(Badge.STREAK_3);
        if (currentStreak >= 7) out.add(Badge.STREAK_7);
        return out;
    }

    public static List<Badge> badgesForReward(int rank) {
        return rank == 1 ? List.of(Badge.PODIUM, Badge.CHAMPION) : List.of(Badge.PODIUM);
    }
}
