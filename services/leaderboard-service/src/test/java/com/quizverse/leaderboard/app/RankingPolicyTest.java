package com.quizverse.leaderboard.app;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RankingPolicyTest {

    @Test
    void higherScoreWinsThenShorterTime() {
        double a = RankingPolicy.composite(85.5, 120);
        double b = RankingPolicy.composite(85.5, 90);
        double c = RankingPolicy.composite(90, 600);
        assertThat(c).isGreaterThan(b);
        assertThat(b).isGreaterThan(a);
    }

    @Test
    void compositeIsReversible() {
        double x = RankingPolicy.composite(72.25, 345);
        assertThat(RankingPolicy.scoreOf(x)).isEqualTo(72.25);
        assertThat(RankingPolicy.timeOf(x)).isEqualTo(345);
    }

    @Test
    void rewardsAreThreeTwoOne() {
        List<Integer> rewards = List.of(3, 2, 1);
        assertThat(RankingPolicy.rewardFor(1, rewards)).isEqualTo(3);
        assertThat(RankingPolicy.rewardFor(2, rewards)).isEqualTo(2);
        assertThat(RankingPolicy.rewardFor(3, rewards)).isEqualTo(1);
        assertThat(RankingPolicy.rewardFor(4, rewards)).isZero();
    }
}
