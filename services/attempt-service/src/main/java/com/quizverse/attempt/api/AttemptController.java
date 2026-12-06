package com.quizverse.attempt.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.quizverse.attempt.app.AttemptService;
import com.quizverse.attempt.domain.Attempt;
import com.quizverse.attempt.grading.QuestionSanitizer;
import com.quizverse.chassis.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/attempts")
public class AttemptController {

    private final AttemptService service;

    public AttemptController(AttemptService service) {
        this.service = service;
    }

    public record StartRequest(@NotBlank String quizId) { }

    public record AnswerRequest(@NotNull JsonNode answer) { }

    public record GradeRequest(@NotBlank String questionId, double points) { }

    public record AttemptSummary(UUID id, String quizId, String quizTitle, String status, String rejectionReason,
                                 Instant createdAt, Instant startedAt, Instant deadline, Instant submittedAt,
                                 BigDecimal score, BigDecimal maxScore, Integer correctCount, Integer timeTakenSeconds,
                                 Boolean firstAttempt, boolean pendingReview, int creditCost, String userId,
                                 String displayName) {
        static AttemptSummary of(Attempt a) {
            return new AttemptSummary(a.getId(), a.getQuizId(), a.getQuizTitle(), a.getStatus().name(),
                    a.getRejectionReason(), a.getCreatedAt(), a.getStartedAt(), a.getDeadline(), a.getSubmittedAt(),
                    a.getScore(), a.getMaxScore(), a.getCorrectCount(), a.getTimeTakenSeconds(), a.getFirstAttempt(),
                    a.isPendingReview(), a.getCreditCost(), a.getUserId(), a.getDisplayName());
        }
    }

    /** Full attempt view: sanitized questions while ACTIVE, detailed results with answer key once completed. */
    public record AttemptView(AttemptSummary attempt, Instant serverTime, long remainingSeconds, int durationSeconds,
                              JsonNode questions, JsonNode answers, JsonNode results) { }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public AttemptSummary start(@Valid @RequestBody StartRequest req) {
        return AttemptSummary.of(service.start(CurrentUser.id(), CurrentUser.displayName(), req.quizId()));
    }

    @GetMapping("/{id}")
    public AttemptView get(@PathVariable UUID id) {
        return view(service.view(id, CurrentUser.id(), CurrentUser.isAdmin()));
    }

    @PutMapping("/{id}/answers/{questionId}")
    public Map<String, Object> answer(@PathVariable UUID id, @PathVariable String questionId,
                                      @Valid @RequestBody AnswerRequest req) {
        Attempt a = service.saveAnswer(id, CurrentUser.id(), questionId, req.answer());
        return Map.of("saved", true, "serverTime", Instant.now(),
                "remainingSeconds", Math.max(0, Duration.between(Instant.now(), a.getDeadline()).getSeconds()));
    }

    @PostMapping("/{id}/submit")
    public AttemptView submit(@PathVariable UUID id) {
        return view(service.submit(id, CurrentUser.id()));
    }

    @PostMapping("/{id}/cancel")
    public AttemptSummary cancel(@PathVariable UUID id) {
        return AttemptSummary.of(service.cancel(id, CurrentUser.id()));
    }

    @GetMapping("/me")
    public Page<AttemptSummary> history(@RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size) {
        return service.history(CurrentUser.id(), PageRequest.of(page, Math.min(size, 50))).map(AttemptSummary::of);
    }

    /** The caller's latest (open or completed) attempt of a quiz; 204 if none. Used by the quiz detail screen. */
    @GetMapping("/me/quizzes/{quizId}")
    public ResponseEntity<AttemptSummary> myAttemptFor(@PathVariable String quizId) {
        return service.latestFor(CurrentUser.id(), quizId).map(AttemptSummary::of).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    // ---------------- admin ----------------

    @GetMapping("/admin/reviews")
    public Page<AttemptSummary> reviews(@RequestParam(defaultValue = "0") int page) {
        return service.pendingReviews(PageRequest.of(page, 20)).map(AttemptSummary::of);
    }

    @PostMapping("/admin/{id}/grade")
    public AttemptView grade(@PathVariable UUID id, @Valid @RequestBody GradeRequest req) {
        return view(service.gradeManually(id, req.questionId(), req.points()));
    }

    @GetMapping("/admin/stats")
    public Map<String, Long> stats() {
        return service.stats();
    }

    // ---------------- mapping ----------------

    private AttemptView view(Attempt a) {
        Instant now = Instant.now();
        long remaining = a.getStatus() == Attempt.Status.ACTIVE
                ? Math.max(0, Duration.between(now, a.getDeadline()).getSeconds()) : 0;
        JsonNode answers = service.read(a.getAnswers());
        JsonNode questions = null;
        JsonNode results = null;
        if (a.getStatus() == Attempt.Status.ACTIVE) {
            questions = QuestionSanitizer.sanitize(service.questions(a), a.getId().toString());
        } else if (a.isCompleted()) {
            JsonNode scores = service.read(a.getQuestionScores() == null ? "{}" : a.getQuestionScores());
            ArrayNode list = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.arrayNode();
            // results keep the authored order and include the answer key + explanation
            for (JsonNode q : service.questions(a)) {
                ObjectNode r = list.addObject();
                String qid = q.path("id").asText();
                r.set("question", QuestionSanitizer.withPublicTokens(q, a.getId().toString()));
                r.set("yourAnswer", answers.get(qid));
                r.set("score", scores.get(qid));
            }
            results = list;
        }
        return new AttemptView(AttemptSummary.of(a), now, remaining, a.getDurationSeconds(), questions, answers, results);
    }
}
