package com.quizverse.catalog.app;

import com.fasterxml.jackson.core.type.TypeReference;
import com.quizverse.catalog.domain.Category;
import com.quizverse.catalog.domain.CategoryRepository;
import com.quizverse.catalog.domain.Question;
import com.quizverse.catalog.domain.Quiz;
import com.quizverse.catalog.domain.QuizRepository;
import com.quizverse.catalog.domain.QuizValidator;
import com.quizverse.chassis.events.EventEnvelope;
import com.quizverse.chassis.events.EventFactory;
import com.quizverse.chassis.events.Topics;
import com.quizverse.chassis.security.CurrentUser;
import com.quizverse.chassis.web.ApiException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class CatalogService {

    public record CategoryNode(String id, String name, String icon, int sortOrder, List<CategoryNode> children) { }

    public record QuizSummary(String id, String title, String description, String categoryId, String categoryName,
                              String subcategoryId, String subcategoryName, List<String> tags, String difficulty,
                              int durationSeconds, int creditCost, String coverImageUrl, int questionCount,
                              double maxScore, List<String> questionTypes, String status, Instant publishedAt) { }

    private final QuizRepository quizzes;
    private final CategoryRepository categories;
    private final MongoTemplate mongo;
    private final EventFactory events;
    private final JsonCache cache;

    public CatalogService(QuizRepository quizzes, CategoryRepository categories, MongoTemplate mongo,
                          EventFactory events, JsonCache cache) {
        this.quizzes = quizzes;
        this.categories = categories;
        this.mongo = mongo;
        this.events = events;
        this.cache = cache;
    }

    // ------------------------------------------------------------------ categories

    public List<CategoryNode> categoryTree() {
        return cache.get("catalog:categories", new TypeReference<>() { }, Duration.ofMinutes(30), () -> {
            List<Category> all = categories.findAll();
            return all.stream().filter(c -> c.getParentId() == null)
                    .sorted(Comparator.comparingInt(Category::getSortOrder))
                    .map(root -> new CategoryNode(root.getId(), root.getName(), root.getIcon(), root.getSortOrder(),
                            all.stream().filter(c -> root.getId().equals(c.getParentId()))
                                    .sorted(Comparator.comparingInt(Category::getSortOrder))
                                    .map(c -> new CategoryNode(c.getId(), c.getName(), c.getIcon(), c.getSortOrder(), List.of()))
                                    .toList()))
                    .toList();
        });
    }

    public Category saveCategory(Category c) {
        if (c.getId() == null || !c.getId().matches("^[a-z0-9-]{2,40}$")) {
            throw ApiException.badRequest("INVALID_SLUG", "Kategori id'si küçük harf/rakam/tire olmalı");
        }
        if (c.getParentId() != null && !categories.existsById(c.getParentId())) {
            throw ApiException.badRequest("PARENT_NOT_FOUND", "Üst kategori bulunamadı");
        }
        Category saved = categories.save(c);
        cache.evict("catalog:categories");
        return saved;
    }

    public void deleteCategory(String id) {
        if (!categories.findByParentId(id).isEmpty() || quizzes.countByCategoryIdOrSubcategoryId(id, id) > 0) {
            throw ApiException.conflict("CATEGORY_IN_USE", "Kategori kullanımda (alt kategori veya quiz var)");
        }
        categories.deleteById(id);
        cache.evict("catalog:categories");
    }

    public List<String> tags() {
        return cache.get("catalog:tags", new TypeReference<>() { }, Duration.ofMinutes(10), () ->
                mongo.findDistinct(Query.query(Criteria.where("status").is(Quiz.Status.PUBLISHED)), "tags", Quiz.class, String.class)
                        .stream().sorted().toList());
    }

    // ------------------------------------------------------------------ quizzes (public)

    public QuizSummary publicSummary(String id) {
        return cache.get("catalog:quiz:" + id, new TypeReference<>() { }, Duration.ofMinutes(10), () -> {
            Quiz q = quizzes.findById(id).filter(x -> x.getStatus() == Quiz.Status.PUBLISHED)
                    .orElseThrow(() -> ApiException.notFound("Quiz"));
            return summary(q);
        });
    }

    // ------------------------------------------------------------------ quizzes (admin)

    public Page<QuizSummary> search(String status, String q, int page, int size) {
        Query query = new Query();
        if (status != null && !status.isBlank()) {
            query.addCriteria(Criteria.where("status").is(Quiz.Status.valueOf(status)));
        }
        if (q != null && !q.isBlank()) {
            query.addCriteria(Criteria.where("title").regex(Pattern.quote(q.trim()), "i"));
        }
        PageRequest pr = PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "updatedAt"));
        List<Quiz> list = mongo.find(Query.of(query).with(pr), Quiz.class);
        return PageableExecutionUtils.getPage(list.stream().map(this::summary).toList(), pr,
                () -> mongo.count(Query.of(query), Quiz.class));
    }

    public Quiz get(String id) {
        return quizzes.findById(id).orElseThrow(() -> ApiException.notFound("Quiz"));
    }

    public Quiz create(Quiz input) {
        input.setId(null);
        input.setVersion(null);
        input.setStatus(Quiz.Status.DRAFT);
        input.setPendingEvents(new ArrayList<>());
        input.setCreatedAt(Instant.now());
        input.setUpdatedAt(Instant.now());
        input.setCreatedBy(CurrentUser.idOrNull());
        normalize(input);
        return quizzes.save(input);
    }

    public Quiz update(String id, Quiz input) {
        Quiz existing = get(id);
        if (existing.getStatus() == Quiz.Status.ARCHIVED) {
            throw ApiException.conflict("ARCHIVED", "Arşivlenmiş quiz düzenlenemez");
        }
        if (input.getVersion() != null && !input.getVersion().equals(existing.getVersion())) {
            throw ApiException.conflict("STALE_VERSION", "Quiz başka biri tarafından değiştirildi, sayfayı yenileyin");
        }
        existing.setTitle(input.getTitle());
        existing.setDescription(input.getDescription());
        existing.setCategoryId(input.getCategoryId());
        existing.setSubcategoryId(input.getSubcategoryId());
        existing.setTags(input.getTags());
        existing.setDifficulty(input.getDifficulty());
        existing.setDurationSeconds(input.getDurationSeconds());
        existing.setCreditCost(input.getCreditCost());
        existing.setCoverImageUrl(input.getCoverImageUrl());
        existing.setQuestions(input.getQuestions());
        existing.setUpdatedAt(Instant.now());
        normalize(existing);
        if (existing.getStatus() == Quiz.Status.PUBLISHED) {
            requireValid(existing);
            enqueue(existing, "QuizUpdated");
        }
        Quiz saved = quizzes.save(existing);
        evictQuiz(id);
        return saved;
    }

    public Quiz publish(String id) {
        Quiz quiz = get(id);
        requireValid(quiz);
        if (categories.findById(quiz.getCategoryId()).isEmpty()) {
            throw ApiException.badRequest("CATEGORY_NOT_FOUND", "Kategori bulunamadı");
        }
        quiz.markPublished();
        enqueue(quiz, "QuizPublished");
        Quiz saved = quizzes.save(quiz);
        evictQuiz(id);
        return saved;
    }

    public Quiz archive(String id) {
        Quiz quiz = get(id);
        quiz.archive();
        quiz.addPendingEvent(pending(quiz, "QuizArchived", Map.of("quizId", quiz.getId())));
        Quiz saved = quizzes.save(quiz);
        evictQuiz(id);
        return saved;
    }

    public void deleteDraft(String id) {
        Quiz quiz = get(id);
        if (quiz.getStatus() != Quiz.Status.DRAFT) {
            throw ApiException.conflict("NOT_DRAFT", "Sadece taslak quizler silinebilir; yayındakileri arşivleyin");
        }
        quizzes.delete(quiz);
    }

    public Map<String, Long> stats() {
        Map<String, Long> m = new LinkedHashMap<>();
        for (Quiz.Status s : Quiz.Status.values()) {
            m.put(s.name().toLowerCase(), quizzes.countByStatus(s));
        }
        return m;
    }

    // ------------------------------------------------------------------ helpers

    private void requireValid(Quiz quiz) {
        List<String> errors = QuizValidator.validate(quiz);
        if (!errors.isEmpty()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "QUIZ_INVALID", String.join(" | ", errors));
        }
    }

    private void normalize(Quiz quiz) {
        if (quiz.getTags() != null) {
            quiz.setTags(quiz.getTags().stream().map(t -> t.trim().toLowerCase()).filter(t -> !t.isBlank()).distinct().toList());
        }
        for (Question q : quiz.getQuestions()) {
            if (q.getId() == null || q.getId().isBlank()) {
                q.setId(UUID.randomUUID().toString().substring(0, 8));
            }
        }
    }

    /** Full quiz snapshot (incl. answer key) for internal consumers: attempt-service keeps a replica (3.4). */
    private void enqueue(Quiz quiz, String type) {
        Map<String, Object> payload = new LinkedHashMap<>();
        QuizSummary s = summary(quiz);
        payload.put("summary", s);
        payload.put("questions", quiz.getQuestions());
        payload.put("quizVersion", quiz.getVersion() == null ? 0 : quiz.getVersion() + 1);
        quiz.addPendingEvent(pending(quiz, type, payload));
    }

    Quiz.PendingEvent pending(Quiz quiz, String type, Object payload) {
        EventEnvelope env = events.create(type, "Quiz", quiz.getId() == null ? "new" : quiz.getId(), payload);
        return new Quiz.PendingEvent(env.eventId(), Topics.QUIZ_EVENTS, events.toJson(env));
    }

    public QuizSummary summary(Quiz q) {
        String catName = categories.findById(q.getCategoryId() == null ? "" : q.getCategoryId()).map(Category::getName).orElse(null);
        String subName = q.getSubcategoryId() == null ? null
                : categories.findById(q.getSubcategoryId()).map(Category::getName).orElse(null);
        return new QuizSummary(q.getId(), q.getTitle(), q.getDescription(), q.getCategoryId(), catName,
                q.getSubcategoryId(), subName, q.getTags(), q.getDifficulty().name(), q.getDurationSeconds(),
                q.getCreditCost(), q.getCoverImageUrl(), q.getQuestions().size(), q.maxScore(),
                q.getQuestions().stream().map(x -> x.getType() == null ? "?" : x.getType().name()).distinct().toList(),
                q.getStatus().name(), q.getPublishedAt());
    }

    private void evictQuiz(String id) {
        cache.evict("catalog:quiz:" + id, "catalog:tags");
    }
}
