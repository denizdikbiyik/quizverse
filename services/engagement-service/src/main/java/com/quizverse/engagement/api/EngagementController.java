package com.quizverse.engagement.api;

import com.quizverse.chassis.security.CurrentUser;
import com.quizverse.engagement.app.EngagementService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/engagement")
public class EngagementController {

    private final EngagementService service;

    public EngagementController(EngagementService service) {
        this.service = service;
    }

    public record RatingRequest(@Min(1) @Max(5) int stars, @Size(max = 500) String comment) { }

    public record ReportRequest(@NotBlank @Size(max = 64) String quizId, @Size(max = 200) String quizTitle,
                                @NotBlank @Size(max = 64) String questionId, @NotBlank String reason,
                                @Size(max = 500) String comment) { }

    public record ResolveRequest(@NotBlank String status, @Size(max = 500) String note) { }

    /** Streak, counters and the badge catalog with earned flags. */
    @GetMapping("/me")
    public Map<String, Object> me() {
        return service.profile(CurrentUser.id());
    }

    @GetMapping("/quizzes/{quizId}/ratings")
    public Map<String, Object> ratings(@PathVariable String quizId) {
        return service.ratings(quizId, CurrentUser.id());
    }

    @PutMapping("/quizzes/{quizId}/rating")
    public Map<String, Object> rate(@PathVariable String quizId, @Valid @RequestBody RatingRequest req) {
        return service.rate(CurrentUser.id(), CurrentUser.displayName(), quizId, req.stars(), req.comment());
    }

    @PostMapping("/reports")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> report(@Valid @RequestBody ReportRequest req) {
        return service.report(CurrentUser.id(), req.quizId(), req.quizTitle(), req.questionId(), req.reason(), req.comment());
    }

    @GetMapping("/me/reports")
    public List<Map<String, Object>> myReports() {
        return service.myReports(CurrentUser.id());
    }

    // ---------------- admin ----------------

    @GetMapping("/admin/reports")
    public List<Map<String, Object>> reports(@RequestParam(required = false) String status) {
        return service.reports(status == null || status.isBlank() ? null : status);
    }

    @PostMapping("/admin/reports/{id}/resolve")
    public Map<String, Object> resolve(@PathVariable UUID id, @Valid @RequestBody ResolveRequest req) {
        service.resolve(id, req.status(), req.note(), CurrentUser.id());
        return Map.of("id", id, "status", req.status());
    }

    @GetMapping("/admin/ratings")
    public List<Map<String, Object>> ratingOverview() {
        return service.ratingOverview();
    }
}
