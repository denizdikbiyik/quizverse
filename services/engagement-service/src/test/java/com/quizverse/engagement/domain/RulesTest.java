package com.quizverse.engagement.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class RulesTest {

    private static final LocalDate D = LocalDate.of(2026, 12, 4);

    @Test
    void streakGrowsOnConsecutiveDaysAndResetsAfterAGap() {
        Rules.Streak s = new Rules.Streak(0, 0, null);
        s = Rules.onActivity(s, D);
        assertThat(s.current()).isEqualTo(1);
        s = Rules.onActivity(s, D);                 // same day: unchanged
        assertThat(s.current()).isEqualTo(1);
        s = Rules.onActivity(s, D.plusDays(1));
        s = Rules.onActivity(s, D.plusDays(2));
        assertThat(s.current()).isEqualTo(3);
        s = Rules.onActivity(s, D.plusDays(5));     // gap
        assertThat(s.current()).isEqualTo(1);
        assertThat(s.longest()).isEqualTo(3);
    }

    @Test
    void visibleStreakDropsToZeroAfterAMissedDay() {
        Rules.Streak s = new Rules.Streak(4, 4, D);
        assertThat(Rules.visibleStreak(s, D.plusDays(1))).isEqualTo(4);
        assertThat(Rules.visibleStreak(s, D.plusDays(2))).isZero();
    }

    @Test
    void completionBadges() {
        assertThat(Rules.badgesForCompletion(1, 1, 60, 60, 100, 300, false))
                .containsExactlyInAnyOrder(Rules.Badge.FIRST_QUIZ, Rules.Badge.PERFECT, Rules.Badge.SPEEDY);
        assertThat(Rules.badgesForCompletion(5, 3, 10, 60, 280, 300, false))
                .containsExactlyInAnyOrder(Rules.Badge.FIRST_QUIZ, Rules.Badge.QUIZ_3, Rules.Badge.QUIZ_5, Rules.Badge.STREAK_3);
        // a perfect score is not awarded while an essay is still waiting for manual grading
        assertThat(Rules.badgesForCompletion(1, 1, 60, 60, 280, 300, true)).doesNotContain(Rules.Badge.PERFECT);
    }

    @Test
    void rewardBadges() {
        assertThat(Rules.badgesForReward(1)).containsExactly(Rules.Badge.PODIUM, Rules.Badge.CHAMPION);
        assertThat(Rules.badgesForReward(3)).containsExactly(Rules.Badge.PODIUM);
    }
}
