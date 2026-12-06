package com.quizverse.catalog.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Quiz aggregate (DDD, Microservices Patterns 5.2). Questions are part of the aggregate.
 * Pending events are stored inside the same document, which gives an atomic "outbox"
 * without needing multi-document transactions (single-document atomicity in MongoDB).
 */
@Document("quizzes")
public class Quiz {

    public enum Status { DRAFT, PUBLISHED, ARCHIVED }
    public enum Difficulty { EASY, MEDIUM, HARD }

    public record PendingEvent(String eventId, String topic, String json) { }

    @Id
    private String id;
    private String title;
    private String description;
    @Indexed
    private String categoryId;
    @Indexed
    private String subcategoryId;
    private List<String> tags = new ArrayList<>();
    private Difficulty difficulty = Difficulty.MEDIUM;
    private int durationSeconds = 300;
    private int creditCost = 1;
    private String coverImageUrl;
    @Indexed
    private Status status = Status.DRAFT;
    private List<Question> questions = new ArrayList<>();
    private Instant createdAt;
    private Instant updatedAt;
    private Instant publishedAt;
    private String createdBy;
    @Version
    private Long version;
    private List<PendingEvent> pendingEvents = new ArrayList<>();

    public void addPendingEvent(PendingEvent e) {
        pendingEvents.add(e);
    }

    public void markPublished() {
        status = Status.PUBLISHED;
        if (publishedAt == null) {
            publishedAt = Instant.now();
        }
        updatedAt = Instant.now();
    }

    public void archive() {
        status = Status.ARCHIVED;
        updatedAt = Instant.now();
    }

    public double maxScore() {
        return questions.stream().mapToDouble(Question::getPoints).sum();
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getCategoryId() { return categoryId; }
    public void setCategoryId(String categoryId) { this.categoryId = categoryId; }
    public String getSubcategoryId() { return subcategoryId; }
    public void setSubcategoryId(String subcategoryId) { this.subcategoryId = subcategoryId; }
    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = tags; }
    public Difficulty getDifficulty() { return difficulty; }
    public void setDifficulty(Difficulty difficulty) { this.difficulty = difficulty; }
    public int getDurationSeconds() { return durationSeconds; }
    public void setDurationSeconds(int durationSeconds) { this.durationSeconds = durationSeconds; }
    public int getCreditCost() { return creditCost; }
    public void setCreditCost(int creditCost) { this.creditCost = creditCost; }
    public String getCoverImageUrl() { return coverImageUrl; }
    public void setCoverImageUrl(String coverImageUrl) { this.coverImageUrl = coverImageUrl; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public List<Question> getQuestions() { return questions; }
    public void setQuestions(List<Question> questions) { this.questions = questions; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public Instant getPublishedAt() { return publishedAt; }
    public void setPublishedAt(Instant publishedAt) { this.publishedAt = publishedAt; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
    public List<PendingEvent> getPendingEvents() { return pendingEvents; }
    public void setPendingEvents(List<PendingEvent> pendingEvents) { this.pendingEvents = pendingEvents; }
}
