package com.quizverse.leaderboard.app;

import com.quizverse.chassis.events.DomainEventPublisher;
import com.quizverse.chassis.events.Topics;
import com.quizverse.chassis.web.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class LeaderboardService {

    private static final Logger log = LoggerFactory.getLogger(LeaderboardService.class);

    public record Entry(int rank, String userId, String displayName, double score, double maxScore, int timeTakenSeconds) { }

    public record Board(long seasonId, String seasonLabel, String quizId, List<Entry> top, Entry me, long participants) { }

    private final JdbcTemplate jdbc;
    private final StringRedisTemplate redis;
    private final DomainEventPublisher events;
    private final List<Integer> rewards;
    private final TransactionTemplate tx;

    public LeaderboardService(JdbcTemplate jdbc, StringRedisTemplate redis, DomainEventPublisher events,
                              @Value("${leaderboard.rewards:3,2,1}") String rewards, TransactionTemplate tx) {
        this.tx = tx;
        this.jdbc = jdbc;
        this.redis = redis;
        this.events = events;
        this.rewards = Arrays.stream(rewards.split(",")).map(String::trim).map(Integer::parseInt).toList();
    }

    private static String key(long seasonId, String quizId) {
        return "lb:" + seasonId + ":" + quizId;
    }

    public long currentSeasonId() {
        return jdbc.queryForObject("SELECT id FROM season WHERE status = 'OPEN'", Long.class);
    }

    // ------------------------------------------------------------------ write side

    /** Only the user's FIRST completed attempt of a quiz enters the board (no reward farming by retrying). */
    @Transactional
    public void recordAttempt(String attemptId, String userId, String displayName, String quizId, String quizTitle,
                              double score, double maxScore, int timeTaken, Instant submittedAt) {
        long season = currentSeasonId();
        int inserted = jdbc.update("""
                INSERT INTO leaderboard_entry (season_id, quiz_id, user_id, attempt_id, display_name, quiz_title, score,
                       max_score, time_taken_seconds, submitted_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING""",
                season, quizId, userId, attemptId, displayName, quizTitle, BigDecimal.valueOf(score),
                BigDecimal.valueOf(maxScore), timeTaken, Timestamp.from(submittedAt));
        if (inserted == 1) {
            zadd(season, quizId, userId, score, timeTaken);
        }
    }

    /** Essay graded later: the entry (if any, in any season) is updated. */
    @Transactional
    public void rescore(String attemptId, double score) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "UPDATE leaderboard_entry SET score = ? WHERE attempt_id = ? RETURNING season_id, quiz_id, user_id, time_taken_seconds",
                BigDecimal.valueOf(score), attemptId);
        for (Map<String, Object> r : rows) {
            zadd(((Number) r.get("season_id")).longValue(), (String) r.get("quiz_id"), (String) r.get("user_id"),
                    score, ((Number) r.get("time_taken_seconds")).intValue());
        }
    }

    @Transactional
    public void rememberName(String userId, String name) {
        jdbc.update("INSERT INTO user_name (user_id, display_name) VALUES (?, ?) " +
                "ON CONFLICT (user_id) DO UPDATE SET display_name = EXCLUDED.display_name", userId, name);
    }

    private void zadd(long season, String quizId, String userId, double score, int time) {
        try {
            redis.opsForZSet().add(key(season, quizId), userId, RankingPolicy.composite(score, time));
        } catch (Exception e) {
            log.warn("Redis unavailable, board will be rebuilt from Postgres on read: {}", e.getMessage());
        }
    }

    // ------------------------------------------------------------------ read side

    public Board board(String quizId, Long seasonId, String me) {
        long season = seasonId != null ? seasonId : currentSeasonId();
        String label = jdbc.queryForObject("SELECT label FROM season WHERE id = ?", String.class, season);
        String k = key(season, quizId);
        try {
            Long size = redis.opsForZSet().zCard(k);
            if (size == null || size == 0) {
                rebuild(season, quizId);
            }
            Set<ZSetOperations.TypedTuple<String>> top = redis.opsForZSet().reverseRangeWithScores(k, 0, 19);
            Map<String, String> names = names();
            Map<String, Double> maxScores = maxScores(season, quizId);
            List<Entry> entries = new ArrayList<>();
            int rank = 0;
            if (top != null) {
                for (ZSetOperations.TypedTuple<String> t : top) {
                    rank++;
                    entries.add(toEntry(rank, t.getValue(), t.getScore(), names, maxScores));
                }
            }
            Entry mine = null;
            if (me != null) {
                Long r = redis.opsForZSet().reverseRank(k, me);
                Double sc = redis.opsForZSet().score(k, me);
                if (r != null && sc != null) {
                    mine = toEntry(r.intValue() + 1, me, sc, names, maxScores);
                }
            }
            Long total = redis.opsForZSet().zCard(k);
            return new Board(season, label, quizId, entries, mine, total == null ? 0 : total);
        } catch (Exception e) {
            log.warn("Redis read failed, falling back to Postgres: {}", e.getMessage());
            return boardFromDb(season, label, quizId, me);
        }
    }

    private Entry toEntry(int rank, String userId, Double composite, Map<String, String> names, Map<String, Double> max) {
        double c = composite == null ? 0 : composite;
        return new Entry(rank, userId, names.getOrDefault(userId, "Oyuncu"), RankingPolicy.scoreOf(c),
                max.getOrDefault(userId, 0.0), RankingPolicy.timeOf(c));
    }

    private void rebuild(long season, String quizId) {
        jdbc.query("SELECT user_id, score, time_taken_seconds FROM leaderboard_entry WHERE season_id = ? AND quiz_id = ?",
                rs -> {
                    zadd(season, quizId, rs.getString(1), rs.getDouble(2), rs.getInt(3));
                }, season, quizId);
    }

    private Board boardFromDb(long season, String label, String quizId, String me) {
        List<Entry> all = new ArrayList<>();
        Map<String, String> names = names();
        jdbc.query("""
                SELECT user_id, display_name, score, max_score, time_taken_seconds FROM leaderboard_entry
                WHERE season_id = ? AND quiz_id = ? ORDER BY score DESC, time_taken_seconds ASC, submitted_at ASC""",
                rs -> {
                    all.add(new Entry(all.size() + 1, rs.getString(1), names.getOrDefault(rs.getString(1), rs.getString(2)),
                            rs.getDouble(3), rs.getDouble(4), rs.getInt(5)));
                }, season, quizId);
        Entry mine = all.stream().filter(e -> e.userId().equals(me)).findFirst().orElse(null);
        return new Board(season, label, quizId, all.stream().limit(20).toList(), mine, all.size());
    }

    private Map<String, String> names() {
        Map<String, String> m = new HashMap<>();
        jdbc.query("SELECT user_id, display_name FROM user_name", rs -> {
            m.put(rs.getString(1), rs.getString(2));
        });
        return m;
    }

    private Map<String, Double> maxScores(long season, String quizId) {
        Map<String, Double> m = new HashMap<>();
        jdbc.query("SELECT user_id, max_score FROM leaderboard_entry WHERE season_id = ? AND quiz_id = ?",
                rs -> {
                    m.put(rs.getString(1), rs.getDouble(2));
                }, season, quizId);
        return m;
    }

    public List<Map<String, Object>> seasons() {
        return jdbc.queryForList("SELECT id, label, status, started_at, closed_at FROM season ORDER BY id DESC LIMIT 20");
    }

    public List<Map<String, Object>> rewardsOf(String userId) {
        return jdbc.queryForList("""
                SELECT r.id, r.season_id, s.label AS season_label, r.quiz_id, r.quiz_title, r.rank, r.credits, r.created_at
                FROM reward r JOIN season s ON s.id = r.season_id WHERE r.user_id = ? ORDER BY r.created_at DESC""", userId);
    }

    public List<Map<String, Object>> recentRewards() {
        return jdbc.queryForList("""
                SELECT r.id, r.season_id, s.label AS season_label, r.quiz_id, r.quiz_title, r.user_id, r.display_name,
                       r.rank, r.credits, r.created_at
                FROM reward r JOIN season s ON s.id = r.season_id ORDER BY r.created_at DESC LIMIT 100""");
    }

    // ------------------------------------------------------------------ season close

    @Scheduled(cron = "${leaderboard.close-cron}", zone = "Europe/Istanbul")
    public void scheduledClose() {
        try {
            tx.execute(status -> closeSeason());
        } catch (Exception e) {
            log.error("Scheduled season close failed", e);
        }
    }

    /**
     * Closes the open season: the top 3 of every quiz get 3/2/1 credits (LeaderboardRewarded -> wallet-service),
     * then a new season is opened. Runs in one transaction; reward rows are unique per (season, quiz, rank).
     */
    @Transactional
    public Map<String, Object> closeSeason() {
        Map<String, Object> season = jdbc.queryForMap("SELECT id, label FROM season WHERE status = 'OPEN' FOR UPDATE");
        long seasonId = ((Number) season.get("id")).longValue();
        Map<String, String> names = names();
        List<String> quizIds = jdbc.queryForList("SELECT DISTINCT quiz_id FROM leaderboard_entry WHERE season_id = ?",
                String.class, seasonId);
        int rewarded = 0;
        for (String quizId : quizIds) {
            List<Map<String, Object>> top = jdbc.queryForList("""
                    SELECT user_id, display_name, quiz_title FROM leaderboard_entry WHERE season_id = ? AND quiz_id = ?
                    ORDER BY score DESC, time_taken_seconds ASC, submitted_at ASC LIMIT ?""", seasonId, quizId, rewards.size());
            for (int i = 0; i < top.size(); i++) {
                int rank = i + 1;
                int credits = RankingPolicy.rewardFor(rank, rewards);
                if (credits <= 0) continue;
                String userId = (String) top.get(i).get("user_id");
                String name = names.getOrDefault(userId, (String) top.get(i).get("display_name"));
                String quizTitle = (String) top.get(i).get("quiz_title");
                UUID rewardId = UUID.randomUUID();
                jdbc.update("INSERT INTO reward (id, season_id, quiz_id, quiz_title, user_id, display_name, rank, credits, created_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, now())", rewardId, seasonId, quizId, quizTitle, userId, name, rank, credits);
                Map<String, Object> p = new LinkedHashMap<>();
                p.put("rewardId", rewardId.toString());
                p.put("seasonId", seasonId);
                p.put("quizId", quizId);
                p.put("quizTitle", quizTitle);
                p.put("userId", userId);
                p.put("rank", rank);
                p.put("credits", credits);
                events.publish(Topics.LEADERBOARD_EVENTS, "LeaderboardRewarded", "Reward", rewardId.toString(), p);
                rewarded++;
            }
        }
        jdbc.update("UPDATE season SET status = 'CLOSED', closed_at = now() WHERE id = ?", seasonId);
        long count = jdbc.queryForObject("SELECT count(*) FROM season", Long.class);
        jdbc.update("INSERT INTO season (label, status, started_at) VALUES (?, 'OPEN', now())", "Sezon " + (count + 1));
        events.publish(Topics.LEADERBOARD_EVENTS, "SeasonClosed", "Season", Long.toString(seasonId),
                Map.of("seasonId", seasonId, "label", season.get("label"), "quizzes", quizIds.size(), "rewards", rewarded));
        log.info("Season {} closed: {} quizzes, {} rewards", seasonId, quizIds.size(), rewarded);
        return Map.of("closedSeasonId", seasonId, "quizzes", quizIds.size(), "rewards", rewarded);
    }
}
