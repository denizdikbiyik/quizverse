package com.quizverse.attempt.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.quizverse.attempt.domain.Attempt;
import com.quizverse.attempt.domain.AttemptRepository;
import com.quizverse.attempt.domain.QuizSnapshot;
import com.quizverse.attempt.domain.QuizSnapshotRepository;
import com.quizverse.attempt.grading.Grader;
import com.quizverse.chassis.events.DomainEventPublisher;
import com.quizverse.chassis.events.Topics;
import com.quizverse.chassis.web.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Attempt use cases. Starting an attempt is the orchestrated "StartAttempt" saga
 * (Microservices Patterns 4.2): PENDING -> DebitCredits command -> reply -> ACTIVE | REJECTED,
 * with RefundCredits as compensating transaction when a debit arrives for a cancelled/timed-out attempt.
 */
@Service
public class AttemptService {

    private static final Logger log = LoggerFactory.getLogger(AttemptService.class);
    private static final String AGG = "Attempt";
    private static final EnumSet<Attempt.Status> OPEN = EnumSet.of(Attempt.Status.PENDING, Attempt.Status.ACTIVE);

    private final AttemptRepository attempts;
    private final QuizSnapshotRepository snapshots;
    private final DomainEventPublisher events;
    private final ExpiryScheduling expiry;
    private final ObjectMapper mapper;
    private final TransactionTemplate tx;
    private final int graceSeconds;
    private final int pendingTimeoutSeconds;
    private final boolean allowRetake;

    public AttemptService(AttemptRepository attempts, QuizSnapshotRepository snapshots, DomainEventPublisher events,
                          ExpiryScheduling expiry, ObjectMapper mapper, TransactionTemplate tx,
                          @Value("${attempt.grace-seconds:3}") int graceSeconds,
                          @Value("${attempt.pending-timeout-seconds:60}") int pendingTimeoutSeconds,
                          @Value("${attempt.allow-retake:false}") boolean allowRetake) {
        this.allowRetake = allowRetake;
        this.attempts = attempts;
        this.snapshots = snapshots;
        this.events = events;
        this.expiry = expiry;
        this.mapper = mapper;
        this.tx = tx;
        this.graceSeconds = graceSeconds;
        this.pendingTimeoutSeconds = pendingTimeoutSeconds;
    }

    // ------------------------------------------------------------------ start (saga step 1)

    /** Starts a new attempt, or returns the open one (resume) for this quiz. */
    public Attempt start(String userId, String displayName, String quizId) {
        Optional<Attempt> open = attempts.findFirstByUserIdAndQuizIdAndStatusIn(userId, quizId, OPEN);
        if (open.isPresent()) {
            return open.get();
        }
        try {
            return tx.execute(s -> createAttempt(userId, displayName, quizId));
        } catch (DataIntegrityViolationException race) {
            // the unique partial index (semantic lock) rejected a concurrent second start
            return attempts.findFirstByUserIdAndQuizIdAndStatusIn(userId, quizId, OPEN)
                    .orElseThrow(() -> ApiException.conflict("START_CONFLICT", "Lütfen tekrar deneyin"));
        }
    }

    private Attempt createAttempt(String userId, String displayName, String quizId) {
        // business rule: a quiz can be completed only once per user (configurable: attempt.allow-retake)
        if (!allowRetake && attempts.countCompleted(userId, quizId, new UUID(0L, 0L)) > 0) {
            throw ApiException.conflict("ALREADY_TAKEN", "Bu quizi zaten çözdün; her quiz bir kez çözülebilir");
        }
        QuizSnapshot quiz = snapshots.findById(quizId).filter(QuizSnapshot::isPlayable)
                .orElseThrow(() -> ApiException.notFound("Quiz"));
        Attempt a = attempts.saveAndFlush(Attempt.create(userId, displayName, quiz));
        if (a.getCreditCost() == 0) {
            activate(a);
        } else {
            events.publish(Topics.WALLET_COMMANDS, "DebitCredits", AGG, a.getId().toString(), Map.of(
                    "attemptId", a.getId().toString(), "userId", userId, "amount", a.getCreditCost(),
                    "reason", "Quiz: " + a.getQuizTitle()));
        }
        return a;
    }

    // ------------------------------------------------------------------ saga replies

    @Transactional
    public void onCreditsDebited(UUID attemptId) {
        Attempt a = attempts.lockById(attemptId).orElse(null);
        if (a == null) {
            return;
        }
        if (a.getStatus() == Attempt.Status.PENDING) {
            activate(a);
        } else {
            // compensating transaction: the user cancelled or the saga timed out before the debit happened
            log.info("Refunding credits for attempt {} in status {}", attemptId, a.getStatus());
            events.publish(Topics.WALLET_COMMANDS, "RefundCredits", AGG, attemptId.toString(), Map.of(
                    "attemptId", attemptId.toString(), "userId", a.getUserId(), "amount", a.getCreditCost(),
                    "reason", "İade: " + a.getQuizTitle()));
        }
    }

    @Transactional
    public void onCreditsDebitFailed(UUID attemptId, String reason) {
        attempts.lockById(attemptId).filter(a -> a.getStatus() == Attempt.Status.PENDING).ifPresent(a -> {
            a.reject(reason == null ? "INSUFFICIENT_CREDITS" : reason);
            events.publish(Topics.ATTEMPT_EVENTS, "AttemptRejected", AGG, attemptId.toString(), Map.of(
                    "attemptId", attemptId.toString(), "userId", a.getUserId(), "quizId", a.getQuizId(),
                    "reason", a.getRejectionReason()));
        });
    }

    private void activate(Attempt a) {
        a.activate(Instant.now());
        events.publish(Topics.ATTEMPT_EVENTS, "AttemptStarted", AGG, a.getId().toString(), Map.of(
                "attemptId", a.getId().toString(), "userId", a.getUserId(), "quizId", a.getQuizId(),
                "quizTitle", a.getQuizTitle(), "creditCost", a.getCreditCost(), "deadline", a.getDeadline().toString()));
        expiry.scheduleAfterCommit(a.getId(), a.getDeadline());
    }

    @Transactional
    public Attempt cancel(UUID id, String userId) {
        Attempt a = ownedLocked(id, userId);
        if (a.getStatus() != Attempt.Status.PENDING) {
            throw ApiException.conflict("NOT_PENDING", "Sadece başlatılmayı bekleyen deneme iptal edilebilir");
        }
        a.cancel();
        return a;
    }

    // ------------------------------------------------------------------ answering

    @Transactional(noRollbackFor = ApiException.class) // keep the auto-submit when TIME_UP is thrown
    public Attempt saveAnswer(UUID id, String userId, String questionId, JsonNode answer) {
        Attempt a = ownedLocked(id, userId);
        if (a.isOverdue(Instant.now().minusSeconds(graceSeconds))) {
            finish(a, true);
            throw ApiException.conflict("TIME_UP", "Süre doldu, deneme otomatik teslim edildi");
        }
        if (!a.acceptsAnswers(Instant.now(), graceSeconds)) {
            throw ApiException.conflict("NOT_ACTIVE", "Deneme aktif değil");
        }
        if (findQuestion(a, questionId) == null) {
            throw ApiException.badRequest("UNKNOWN_QUESTION", "Soru bu denemede yok");
        }
        if (answer != null && answer.toString().length() > 5000) {
            throw ApiException.badRequest("ANSWER_TOO_LONG", "Cevap çok uzun");
        }
        ObjectNode answers = (ObjectNode) read(a.getAnswers());
        answers.set(questionId, answer);
        a.setAnswers(answers.toString());
        return a;
    }

    @Transactional
    public Attempt submit(UUID id, String userId) {
        Attempt a = ownedLocked(id, userId);
        if (a.isCompleted()) {
            return a; // idempotent
        }
        if (a.getStatus() != Attempt.Status.ACTIVE) {
            throw ApiException.conflict("NOT_ACTIVE", "Deneme aktif değil");
        }
        finish(a, a.isOverdue(Instant.now()));
        return a;
    }

    /** Called by the RabbitMQ delayed message and the sweeper. */
    @Transactional
    public void expireIfOverdue(UUID id) {
        attempts.lockById(id).filter(a -> a.isOverdue(Instant.now())).ifPresent(a -> finish(a, true));
    }

    /** Fallback for lost/early delayed messages and stuck sagas. */
    @Scheduled(fixedDelay = 20_000, initialDelay = 20_000)
    public void sweep() {
        for (UUID id : attempts.findOverdue(Instant.now())) {
            try {
                tx.executeWithoutResult(s -> expireIfOverdue(id));
            } catch (Exception e) {
                log.warn("Sweeper could not expire {}: {}", id, e.getMessage());
            }
        }
        for (UUID id : attempts.findStalePending(Instant.now().minusSeconds(pendingTimeoutSeconds))) {
            try {
                tx.executeWithoutResult(s -> onCreditsDebitFailed(id, "TIMEOUT"));
            } catch (Exception e) {
                log.warn("Sweeper could not time out {}: {}", id, e.getMessage());
            }
        }
    }

    private void finish(Attempt a, boolean expired) {
        JsonNode questions = read(a.getQuestions());
        JsonNode answers = read(a.getAnswers());
        ObjectNode scores = mapper.createObjectNode();
        double total = 0;
        int correct = 0;
        boolean manual = false;
        for (JsonNode q : questions) {
            String qid = q.path("id").asText();
            Grader.Grade g = Grader.grade(q, answers.get(qid), a.getId().toString());
            ObjectNode s = scores.putObject(qid);
            s.put("earned", g.earned()).put("max", g.max()).put("correct", g.correct()).put("manual", g.manual());
            if (g.manual() && answers.hasNonNull(qid)) {
                s.put("reviewed", false);
                manual = true;
            }
            total += g.earned();
            if (g.correct()) correct++;
        }
        total = Math.max(0, Math.round(total * 100.0) / 100.0);
        boolean first = attempts.countCompleted(a.getUserId(), a.getQuizId(), a.getId()) == 0;
        a.complete(expired, Instant.now(), total, correct, manual, scores.toString(), first);
        publishCompleted(a, "AttemptCompleted", questions.size(), expired);
    }

    private void publishCompleted(Attempt a, String type, int questionCount, boolean expired) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("attemptId", a.getId().toString());
        p.put("userId", a.getUserId());
        p.put("displayName", a.getDisplayName());
        p.put("quizId", a.getQuizId());
        p.put("quizTitle", a.getQuizTitle());
        p.put("score", a.getScore());
        p.put("maxScore", a.getMaxScore());
        p.put("correctCount", a.getCorrectCount());
        p.put("questionCount", questionCount);
        p.put("timeTakenSeconds", a.getTimeTakenSeconds());
        p.put("durationSeconds", a.getDurationSeconds());
        p.put("firstAttempt", a.getFirstAttempt());
        p.put("expired", expired);
        p.put("pendingReview", a.isPendingReview());
        p.put("submittedAt", a.getSubmittedAt().toString());
        events.publish(Topics.ATTEMPT_EVENTS, type, AGG, a.getId().toString(), p);
    }

    // ------------------------------------------------------------------ manual (essay) grading

    @Transactional
    public Attempt gradeManually(UUID id, String questionId, double points) {
        Attempt a = attempts.findById(id).orElseThrow(() -> ApiException.notFound("Attempt"));
        JsonNode q = findQuestion(a, questionId);
        if (q == null || !"ESSAY".equals(q.path("type").asText())) {
            throw ApiException.badRequest("NOT_ESSAY", "Sadece uzun cevaplı sorular elle puanlanır");
        }
        double max = q.path("points").asDouble(10);
        if (points < 0 || points > max) {
            throw ApiException.badRequest("INVALID_POINTS", "Puan 0 ile " + max + " arasında olmalı");
        }
        ObjectNode scores = (ObjectNode) read(a.getQuestionScores() == null ? "{}" : a.getQuestionScores());
        ObjectNode s = scores.has(questionId) ? (ObjectNode) scores.get(questionId) : scores.putObject(questionId);
        s.put("earned", points).put("max", max).put("correct", points >= max).put("manual", true).put("reviewed", true);
        double total = 0;
        int correct = 0;
        boolean stillPending = false;
        var it = scores.fields();
        while (it.hasNext()) {
            JsonNode v = it.next().getValue();
            total += v.path("earned").asDouble();
            if (v.path("correct").asBoolean()) correct++;
            if (v.path("manual").asBoolean() && v.has("reviewed") && !v.path("reviewed").asBoolean()) stillPending = true;
        }
        a.rescore(Math.max(0, Math.round(total * 100.0) / 100.0), correct, stillPending, scores.toString());
        publishCompleted(a, "AttemptRescored", read(a.getQuestions()).size(), a.getStatus() == Attempt.Status.EXPIRED);
        return a;
    }

    // ------------------------------------------------------------------ queries

    @Transactional
    public Attempt view(UUID id, String userId, boolean admin) {
        Attempt a = admin ? attempts.findById(id).orElseThrow(() -> ApiException.notFound("Attempt")) : owned(id, userId);
        if (a.isOverdue(Instant.now())) {
            finish(a, true); // lazy expiry on read
        }
        return a;
    }

    @Transactional(readOnly = true)
    public Page<Attempt> history(String userId, Pageable pageable) {
        return attempts.findByUserIdOrderByCreatedAtDesc(userId, pageable);
    }

    @Transactional(readOnly = true)
    public Optional<Attempt> latestFor(String userId, String quizId) {
        return attempts.findFirstByUserIdAndQuizIdAndStatusInOrderByCreatedAtDesc(userId, quizId,
                EnumSet.of(Attempt.Status.PENDING, Attempt.Status.ACTIVE, Attempt.Status.SUBMITTED, Attempt.Status.EXPIRED));
    }

    @Transactional(readOnly = true)
    public Page<Attempt> pendingReviews(Pageable pageable) {
        return attempts.findByPendingReviewTrueOrderBySubmittedAtAsc(pageable);
    }

    @Transactional(readOnly = true)
    public Map<String, Long> stats() {
        ZoneId tr = ZoneId.of("Europe/Istanbul");
        Instant today = LocalDate.now(tr).atStartOfDay(tr).toInstant();
        Map<String, Long> m = new LinkedHashMap<>();
        m.put("activeNow", attempts.countByStatus(Attempt.Status.ACTIVE));
        m.put("startedToday", attempts.countByCreatedAtAfter(today));
        m.put("completedToday", attempts.countByStatusInAndSubmittedAtAfter(
                EnumSet.of(Attempt.Status.SUBMITTED, Attempt.Status.EXPIRED), today));
        m.put("pendingReview", attempts.findByPendingReviewTrueOrderBySubmittedAtAsc(Pageable.ofSize(1)).getTotalElements());
        return m;
    }

    // ------------------------------------------------------------------ helpers

    private Attempt owned(UUID id, String userId) {
        Attempt a = attempts.findById(id).orElseThrow(() -> ApiException.notFound("Attempt"));
        if (!a.getUserId().equals(userId)) {
            throw ApiException.notFound("Attempt"); // do not reveal existence of other users' attempts
        }
        return a;
    }

    private Attempt ownedLocked(UUID id, String userId) {
        Attempt a = attempts.lockById(id).orElseThrow(() -> ApiException.notFound("Attempt"));
        if (!a.getUserId().equals(userId)) {
            throw ApiException.notFound("Attempt");
        }
        return a;
    }

    JsonNode findQuestion(Attempt a, String questionId) {
        for (JsonNode q : read(a.getQuestions())) {
            if (questionId.equals(q.path("id").asText())) return q;
        }
        return null;
    }

    public JsonNode read(String json) {
        try {
            return mapper.readTree(json);
        } catch (Exception e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "CORRUPT_DATA", "Stored JSON unreadable");
        }
    }

    public ArrayNode questions(Attempt a) {
        return (ArrayNode) read(a.getQuestions());
    }
}
