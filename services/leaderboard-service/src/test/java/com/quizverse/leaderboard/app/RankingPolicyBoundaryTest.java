package com.quizverse.leaderboard.app;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Boundary values of the composite leaderboard score (score first, then shorter time). */
@DisplayName("Ranking policy boundaries")
class RankingPolicyBoundaryTest {

    @ParameterizedTest(name = "score {0}, time {1}s -> decoded score {2}, time {3}s")
    @CsvSource({
            "0,      0,        0,      0",
            "100,    1,        100,    1",
            "33.333, 59,       33.33,  59",        // scores keep 2 decimals
            "50,     -5,       50,     0",         // negative time is clamped to 0
            "50,     99999999, 50,     9999998"    // time is clamped to the last slot
    })
    void roundTrip(double score, int time, double expectedScore, int expectedTime) {
        double c = RankingPolicy.composite(score, time);
        assertEquals(expectedScore, RankingPolicy.scoreOf(c), 1e-9);
        assertEquals(expectedTime, RankingPolicy.timeOf(c));
    }

    @Test
    @DisplayName("One hundredth of a point beats any time difference")
    void scoreDominatesTime() {
        assertTrue(RankingPolicy.composite(80.01, 7200) > RankingPolicy.composite(80.00, 1));
    }

    @Test
    @DisplayName("Same score: one second faster ranks higher; identical results tie")
    void timeBreaksTies() {
        assertTrue(RankingPolicy.composite(70, 99) > RankingPolicy.composite(70, 100));
        assertEquals(RankingPolicy.composite(70, 100), RankingPolicy.composite(70, 100), 0.0);
    }

    @Test
    @DisplayName("The largest composite stays an exact integer in a double (< 2^53)")
    void noPrecisionLoss() {
        double max = RankingPolicy.composite(100_000, 0);
        assertTrue(max < Math.pow(2, 53));
        assertEquals(100_000.0, RankingPolicy.scoreOf(max), 1e-9);
    }

    @ParameterizedTest(name = "rank {0} -> {1} credits")
    @CsvSource({ "-1, 0", "0, 0", "1, 3", "2, 2", "3, 1", "4, 0", "100, 0" })
    @DisplayName("Reward table 3/2/1 with out-of-range ranks")
    void rewards(int rank, int credits) {
        assertEquals(credits, RankingPolicy.rewardFor(rank, List.of(3, 2, 1)));
    }

    @Test
    @DisplayName("No rewards configured -> nobody is paid")
    void emptyRewards() {
        assertEquals(0, RankingPolicy.rewardFor(1, List.of()));
    }
}
