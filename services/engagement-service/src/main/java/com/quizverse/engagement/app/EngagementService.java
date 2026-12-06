package com.quizverse.engagement.app;

import com.quizverse.chassis.events.DomainEventPublisher;
import com.quizverse.chassis.events.Topics;
import com.quizverse.chassis.web.ApiException;
import com.quizverse.engagement.domain.Rules;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class EngagementService {

    public static final Set<String> REASONS = Set.of("WRONG_ANSWER", "TYPO", "UNCLEAR", "OFFENSIVE", "OTHER");

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher events;
    private final ZoneId zone;
    private final int maxOpenReports;

    public EngagementService(JdbcTemplate jdbc, DomainEventPublisher events,
                             @Value("${engagement.zone:Europe/Istanbul}") String zone,
                             @Value("${engagement.max-open-reports-per-user:20}") int maxOpenReports) {
        this.jdbc = jdbc;
        this.events = events;
        this.zone = ZoneId.of(zone);
        this.maxOpenReports = maxOpenReports;
    }

    // ------------------------------------------------------------------ event handlers (choreography)

    @Transactional
    public void onAttemptCompleted(String userId, String displayName, String attemptId, String quizId, String quizTitle,
                                   double score, double maxScore, int timeTaken, int duration, boolean pendingReview,
                                   Instant submittedAt) {
        ensureUser(userId, displayName);
        int inserted = jdbc.update("""
                INSERT INTO completed_quiz (user_id, quiz_id, quiz_title, attempt_id, completed_at) VALUES (?, ?, ?, ?, ?)
                ON CONFLICT DO NOTHING""", userId, quizId, quizTitle, attemptId, Timestamp.from(submittedAt));
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT current_streak, longest_streak, last_active_date, completed_count FROM user_activity WHERE user_id = ? FOR UPDATE", userId);
        Rules.Streak before = new Rules.Streak(((Number) row.get("current_streak")).intValue(),
                ((Number) row.get("longest_streak")).intValue(),
                row.get("last_active_date") == null ? null : ((Date) row.get("last_active_date")).toLocalDate());
        Rules.Streak after = Rules.onActivity(before, submittedAt.atZone(zone).toLocalDate());
        int completed = ((Number) row.get("completed_count")).intValue() + inserted;
        boolean perfect = !pendingReview && maxScore > 0 && score >= maxScore - 1e-9;
        jdbc.update("""
                UPDATE user_activity SET current_streak = ?, longest_streak = ?, last_active_date = ?, completed_count = ?,
                       perfect_count = perfect_count + ? WHERE user_id = ?""",
                after.current(), after.longest(), Date.valueOf(after.lastActive()), completed, perfect ? 1 : 0, userId);
        if (after.current() != before.current()) {
            events.publish(Topics.ENGAGEMENT_EVENTS, "StreakUpdated", "User", userId,
                    Map.of("userId", userId, "streak", after.current(), "longest", after.longest()));
        }
        for (Rules.Badge b : Rules.badgesForCompletion(completed, after.current(), score, maxScore, timeTaken, duration, pendingReview)) {
            award(userId, b);
        }
    }

    @Transactional
    public void onRewarded(String userId, int rank) {
        ensureUser(userId, null);
        Rules.badgesForReward(rank).forEach(b -> award(userId, b));
    }

    @Transactional
    public void onPayment(String userId) {
        ensureUser(userId, null);
        award(userId, Rules.Badge.SUPPORTER);
    }

    @Transactional
    public void rememberName(String userId, String name) {
        jdbc.update("""
                INSERT INTO user_activity (user_id, display_name) VALUES (?, ?)
                ON CONFLICT (user_id) DO UPDATE SET display_name = EXCLUDED.display_name""", userId, name);
    }

    private void ensureUser(String userId, String displayName) {
        jdbc.update("INSERT INTO user_activity (user_id, display_name) VALUES (?, ?) ON CONFLICT DO NOTHING", userId, displayName);
    }

    /** Idempotent: a badge is inserted (and announced) only once. */
    private void award(String userId, Rules.Badge badge) {
        int inserted = jdbc.update("INSERT INTO user_badge (user_id, badge, earned_at) VALUES (?, ?, now()) ON CONFLICT DO NOTHING",
                userId, badge.name());
        if (inserted == 1) {
            events.publish(Topics.ENGAGEMENT_EVENTS, "BadgeEarned", "User", userId, Map.of("userId", userId, "badge", badge.name()));
        }
    }

    // ------------------------------------------------------------------ profile (streak + badges)

    @Transactional(readOnly = true)
    public Map<String, Object> profile(String userId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT current_streak, longest_streak, last_active_date, completed_count, perfect_count FROM user_activity WHERE user_id = ?", userId);
        Map<String, Object> out = new LinkedHashMap<>();
        LocalDate today = LocalDate.now(zone);
        if (rows.isEmpty()) {
            out.put("streak", 0);
            out.put("longestStreak", 0);
            out.put("completedCount", 0);
            out.put("perfectCount", 0);
            out.put("activeToday", false);
        } else {
            Map<String, Object> r = rows.get(0);
            LocalDate last = r.get("last_active_date") == null ? null : ((Date) r.get("last_active_date")).toLocalDate();
            Rules.Streak s = new Rules.Streak(((Number) r.get("current_streak")).intValue(), ((Number) r.get("longest_streak")).intValue(), last);
            out.put("streak", Rules.visibleStreak(s, today));
            out.put("longestStreak", s.longest());
            out.put("completedCount", r.get("completed_count"));
            out.put("perfectCount", r.get("perfect_count"));
            out.put("activeToday", today.equals(last));
        }
        Map<String, Object> earned = new LinkedHashMap<>();
        jdbc.query("SELECT badge, earned_at FROM user_badge WHERE user_id = ?", rs -> {
            earned.put(rs.getString(1), rs.getTimestamp(2).toInstant().toString());
        }, userId);
        out.put("badges", Arrays.stream(Rules.Badge.values())
                .map(b -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("code", b.name());
                    m.put("earned", earned.containsKey(b.name()));
                    m.put("earnedAt", earned.get(b.name()));
                    return m;
                }).toList());
        return out;
    }

    // ------------------------------------------------------------------ ratings

    @Transactional
    public Map<String, Object> rate(String userId, String displayName, String quizId, int stars, String comment) {
        if (stars < 1 || stars > 5) {
            throw ApiException.badRequest("INVALID_STARS", "Puan 1 ile 5 arasında olmalı");
        }
        Integer done = jdbc.queryForObject("SELECT count(*) FROM completed_quiz WHERE user_id = ? AND quiz_id = ?",
                Integer.class, userId, quizId);
        if (done == null || done == 0) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_COMPLETED", "Sadece çözdüğün quizi puanlayabilirsin");
        }
        String clean = comment == null ? null : comment.strip();
        if (clean != null && clean.isEmpty()) clean = null;
        jdbc.update("""
                INSERT INTO quiz_rating (user_id, quiz_id, display_name, stars, comment, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, now(), now())
                ON CONFLICT (user_id, quiz_id) DO UPDATE SET stars = EXCLUDED.stars, comment = EXCLUDED.comment,
                    display_name = EXCLUDED.display_name, updated_at = now()""",
                userId, quizId, displayName, stars, clean);
        Integer rated = jdbc.queryForObject("SELECT count(*) FROM quiz_rating WHERE user_id = ?", Integer.class, userId);
        if (rated != null && rated >= 3) {
            award(userId, Rules.Badge.CRITIC);
        }
        Map<String, Object> summary = summary(quizId);
        events.publish(Topics.ENGAGEMENT_EVENTS, "QuizRated", "Quiz", quizId,
                Map.of("quizId", quizId, "userId", userId, "stars", stars,
                        "average", summary.get("average"), "count", summary.get("count")));
        return ratings(quizId, userId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> ratings(String quizId, String userId) {
        Map<String, Object> out = summary(quizId);
        List<Map<String, Object>> mine = jdbc.queryForList(
                "SELECT stars, comment FROM quiz_rating WHERE user_id = ? AND quiz_id = ?", userId, quizId);
        out.put("mine", mine.isEmpty() ? null : mine.get(0));
        Integer done = jdbc.queryForObject("SELECT count(*) FROM completed_quiz WHERE user_id = ? AND quiz_id = ?",
                Integer.class, userId, quizId);
        out.put("canRate", done != null && done > 0);
        out.put("recent", jdbc.queryForList("""
                SELECT display_name, stars, comment, updated_at FROM quiz_rating
                WHERE quiz_id = ? AND comment IS NOT NULL ORDER BY updated_at DESC LIMIT 10""", quizId));
        return out;
    }

    private Map<String, Object> summary(String quizId) {
        Map<String, Object> r = jdbc.queryForMap("SELECT count(*) AS c, coalesce(avg(stars), 0) AS a FROM quiz_rating WHERE quiz_id = ?", quizId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("quizId", quizId);
        out.put("count", ((Number) r.get("c")).longValue());
        out.put("average", new BigDecimal(r.get("a").toString()).setScale(2, RoundingMode.HALF_UP).doubleValue());
        return out;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> ratingOverview() {
        return jdbc.queryForList("""
                SELECT r.quiz_id, max(c.quiz_title) AS quiz_title, count(*) AS count, round(avg(r.stars), 2) AS average,
                       sum(CASE WHEN r.stars <= 2 THEN 1 ELSE 0 END) AS low
                FROM quiz_rating r LEFT JOIN completed_quiz c ON c.quiz_id = r.quiz_id AND c.user_id = r.user_id
                GROUP BY r.quiz_id ORDER BY average ASC""");
    }

    // ------------------------------------------------------------------ question reports

    @Transactional
    public Map<String, Object> report(String userId, String quizId, String quizTitle, String questionId, String reason, String comment) {
        if (!REASONS.contains(reason)) {
            throw ApiException.badRequest("INVALID_REASON", "Geçersiz bildirim nedeni");
        }
        Integer open = jdbc.queryForObject("SELECT count(*) FROM question_report WHERE user_id = ? AND status = 'OPEN'", Integer.class, userId);
        if (open != null && open >= maxOpenReports) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REPORTS", "Çok fazla açık bildirimin var, değerlendirilmesini bekle");
        }
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                    INSERT INTO question_report (id, user_id, quiz_id, quiz_title, question_id, reason, comment, status, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 'OPEN', now())""", id, userId, quizId, quizTitle, questionId, reason,
                    comment == null || comment.isBlank() ? null : comment.strip());
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("ALREADY_REPORTED", "Bu soruyu zaten bildirdin, inceleniyor");
        }
        events.publish(Topics.ENGAGEMENT_EVENTS, "QuestionReported", "QuestionReport", id.toString(),
                Map.of("reportId", id.toString(), "userId", userId, "quizId", quizId, "questionId", questionId, "reason", reason));
        return Map.of("id", id.toString(), "status", "OPEN");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> reports(String status) {
        return jdbc.queryForList("""
                SELECT r.id, r.user_id, a.display_name, r.quiz_id, r.quiz_title, r.question_id, r.reason, r.comment, r.status,
                       r.admin_note, r.created_at, r.resolved_at
                FROM question_report r LEFT JOIN user_activity a ON a.user_id = r.user_id
                WHERE (?::text IS NULL OR r.status = ?::text) ORDER BY r.created_at DESC LIMIT 200""", status, status);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> myReports(String userId) {
        return jdbc.queryForList("""
                SELECT id, quiz_id, quiz_title, question_id, reason, status, admin_note, created_at, resolved_at
                FROM question_report WHERE user_id = ? ORDER BY created_at DESC LIMIT 50""", userId);
    }

    /** Admin decision. An accepted report earns the reporter the WATCHDOG badge. */
    @Transactional
    public void resolve(UUID id, String status, String note, String adminId) {
        if (!Set.of("RESOLVED", "REJECTED").contains(status)) {
            throw ApiException.badRequest("INVALID_STATUS", "status: RESOLVED | REJECTED");
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "UPDATE question_report SET status = ?, admin_note = ?, resolved_by = ?, resolved_at = now() " +
                        "WHERE id = ? AND status = 'OPEN' RETURNING user_id, quiz_id, quiz_title, question_id", status, note, adminId, id);
        if (rows.isEmpty()) {
            throw ApiException.conflict("NOT_OPEN", "Bildirim bulunamadı ya da zaten sonuçlandı");
        }
        Map<String, Object> r = rows.get(0);
        String userId = (String) r.get("user_id");
        if ("RESOLVED".equals(status)) {
            award(userId, Rules.Badge.WATCHDOG);
        }
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("reportId", id.toString());
        p.put("userId", userId);
        p.put("quizId", r.get("quiz_id"));
        p.put("quizTitle", r.get("quiz_title"));
        p.put("questionId", r.get("question_id"));
        p.put("status", status);
        p.put("note", note);
        events.publish(Topics.ENGAGEMENT_EVENTS, "QuestionReportResolved", "QuestionReport", id.toString(), p);
    }
}
