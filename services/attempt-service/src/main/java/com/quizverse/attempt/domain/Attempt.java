package com.quizverse.attempt.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Attempt aggregate — state machine:
 * PENDING --CreditsDebited--> ACTIVE --submit--> SUBMITTED
 *    |                          \--deadline--> EXPIRED
 *    |--CreditsDebitFailed/timeout--> REJECTED
 *    \--user cancel--> CANCELLED
 */
@Entity
@Table(name = "attempt")
public class Attempt {

    public enum Status { PENDING, ACTIVE, SUBMITTED, EXPIRED, REJECTED, CANCELLED }

    @Id
    private UUID id;
    @Column(name = "user_id")
    private String userId;
    @Column(name = "display_name")
    private String displayName;
    @Column(name = "quiz_id")
    private String quizId;
    @Column(name = "quiz_title")
    private String quizTitle;
    @Enumerated(EnumType.STRING)
    private Status status;
    @Column(name = "credit_cost")
    private int creditCost;
    @Column(name = "duration_seconds")
    private int durationSeconds;
    @Column(name = "created_at")
    private Instant createdAt;
    @Column(name = "started_at")
    private Instant startedAt;
    private Instant deadline;
    @Column(name = "submitted_at")
    private Instant submittedAt;
    private String questions;
    private String answers = "{}";
    @Column(name = "question_scores")
    private String questionScores;
    private BigDecimal score;
    @Column(name = "max_score")
    private BigDecimal maxScore;
    @Column(name = "correct_count")
    private Integer correctCount;
    @Column(name = "time_taken_seconds")
    private Integer timeTakenSeconds;
    @Column(name = "first_attempt")
    private Boolean firstAttempt;
    @Column(name = "pending_review")
    private boolean pendingReview;
    @Column(name = "rejection_reason")
    private String rejectionReason;
    @Version
    private long version;

    protected Attempt() {
    }

    public static Attempt create(String userId, String displayName, QuizSnapshot quiz) {
        Attempt a = new Attempt();
        a.id = UUID.randomUUID();
        a.userId = userId;
        a.displayName = displayName;
        a.quizId = quiz.getQuizId();
        a.quizTitle = quiz.getTitle();
        a.status = Status.PENDING;
        a.creditCost = quiz.getCreditCost();
        a.durationSeconds = quiz.getDurationSeconds();
        a.createdAt = Instant.now();
        a.questions = quiz.getQuestions();
        a.maxScore = quiz.getMaxScore();
        return a;
    }

    public void activate(Instant now) {
        require(Status.PENDING);
        status = Status.ACTIVE;
        startedAt = now;
        deadline = now.plusSeconds(durationSeconds);
    }

    public void reject(String reason) {
        require(Status.PENDING);
        status = Status.REJECTED;
        rejectionReason = reason;
    }

    public void cancel() {
        require(Status.PENDING);
        status = Status.CANCELLED;
    }

    public boolean acceptsAnswers(Instant now, int graceSeconds) {
        return status == Status.ACTIVE && now.isBefore(deadline.plusSeconds(graceSeconds));
    }

    public boolean isOverdue(Instant now) {
        return status == Status.ACTIVE && !now.isBefore(deadline);
    }

    public void complete(boolean expired, Instant now, double score, int correct, boolean manualPending,
                         String scoresJson, boolean first) {
        require(Status.ACTIVE);
        status = expired ? Status.EXPIRED : Status.SUBMITTED;
        submittedAt = now.isAfter(deadline) ? deadline : now;
        timeTakenSeconds = (int) Math.max(0, Duration.between(startedAt, submittedAt).getSeconds());
        this.score = BigDecimal.valueOf(score);
        this.correctCount = correct;
        this.pendingReview = manualPending;
        this.questionScores = scoresJson;
        this.firstAttempt = first;
    }

    public void rescore(double score, int correct, boolean manualPending, String scoresJson) {
        if (status != Status.SUBMITTED && status != Status.EXPIRED) {
            throw new IllegalStateException("Attempt not completed");
        }
        this.score = BigDecimal.valueOf(score);
        this.correctCount = correct;
        this.pendingReview = manualPending;
        this.questionScores = scoresJson;
    }

    public boolean isCompleted() {
        return status == Status.SUBMITTED || status == Status.EXPIRED;
    }

    private void require(Status expected) {
        if (status != expected) {
            throw new IllegalStateException("Attempt is " + status + ", expected " + expected);
        }
    }

    public void setAnswers(String answers) { this.answers = answers; }

    public UUID getId() { return id; }
    public String getUserId() { return userId; }
    public String getDisplayName() { return displayName; }
    public String getQuizId() { return quizId; }
    public String getQuizTitle() { return quizTitle; }
    public Status getStatus() { return status; }
    public int getCreditCost() { return creditCost; }
    public int getDurationSeconds() { return durationSeconds; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getDeadline() { return deadline; }
    public Instant getSubmittedAt() { return submittedAt; }
    public String getQuestions() { return questions; }
    public String getAnswers() { return answers; }
    public String getQuestionScores() { return questionScores; }
    public BigDecimal getScore() { return score; }
    public BigDecimal getMaxScore() { return maxScore; }
    public Integer getCorrectCount() { return correctCount; }
    public Integer getTimeTakenSeconds() { return timeTakenSeconds; }
    public Boolean getFirstAttempt() { return firstAttempt; }
    public boolean isPendingReview() { return pendingReview; }
    public String getRejectionReason() { return rejectionReason; }
}
