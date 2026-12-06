package com.quizverse.attempt.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

/** Read-only replica of a published quiz, maintained from quiz.events. */
@Entity
@Table(name = "quiz_snapshot")
public class QuizSnapshot {

    @Id
    @Column(name = "quiz_id")
    private String quizId;
    private String title;
    private String status;
    @Column(name = "duration_seconds")
    private int durationSeconds;
    @Column(name = "credit_cost")
    private int creditCost;
    @Column(name = "max_score")
    private BigDecimal maxScore;
    private String questions;
    @Column(name = "updated_at")
    private Instant updatedAt;

    protected QuizSnapshot() {
    }

    public QuizSnapshot(String quizId) {
        this.quizId = quizId;
    }

    public void update(String title, String status, int durationSeconds, int creditCost, double maxScore, String questionsJson) {
        this.title = title;
        this.status = status;
        this.durationSeconds = durationSeconds;
        this.creditCost = creditCost;
        this.maxScore = BigDecimal.valueOf(maxScore);
        this.questions = questionsJson;
        this.updatedAt = Instant.now();
    }

    public void archive() {
        this.status = "ARCHIVED";
        this.updatedAt = Instant.now();
    }

    public boolean isPlayable() {
        return "PUBLISHED".equals(status);
    }

    public String getQuizId() { return quizId; }
    public String getTitle() { return title; }
    public String getStatus() { return status; }
    public int getDurationSeconds() { return durationSeconds; }
    public int getCreditCost() { return creditCost; }
    public BigDecimal getMaxScore() { return maxScore; }
    public String getQuestions() { return questions; }
}
