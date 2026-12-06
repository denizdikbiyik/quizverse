package com.quizverse.leaderboard.app;

import java.util.List;

/**
 * Ranking rules: higher score first, then shorter time. Encoded into one Redis sorted-set score:
 * composite = round(score * 100) * 10^7 + (10^7 - 1 - min(time, 10^7 - 2)). Max ~ 10^13 < 2^53, so exact in a double.
 */
public final class RankingPolicy {

    private static final long TIME_SLOTS = 10_000_000L;

    private RankingPolicy() {
    }

    public static double composite(double score, int timeTakenSeconds) {
        long s = Math.round(score * 100);
        long t = Math.min(Math.max(timeTakenSeconds, 0), TIME_SLOTS - 2);
        return (double) (s * TIME_SLOTS + (TIME_SLOTS - 1 - t));
    }

    public static double scoreOf(double composite) {
        return Math.floor(composite / TIME_SLOTS) / 100.0;
    }

    public static int timeOf(double composite) {
        long t = (long) composite % TIME_SLOTS;
        return (int) (TIME_SLOTS - 1 - t);
    }

    /** Credits for rank (1-based); 0 if out of the rewarded range. */
    public static int rewardFor(int rank, List<Integer> rewards) {
        return rank >= 1 && rank <= rewards.size() ? rewards.get(rank - 1) : 0;
    }
}
