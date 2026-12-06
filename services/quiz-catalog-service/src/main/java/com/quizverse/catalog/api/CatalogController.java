package com.quizverse.catalog.api;

import com.quizverse.catalog.app.CatalogService;
import com.quizverse.catalog.app.MediaService;
import com.quizverse.catalog.domain.Category;
import com.quizverse.catalog.domain.Quiz;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/catalog")
public class CatalogController {

    private final CatalogService catalog;
    private final MediaService media;

    public CatalogController(CatalogService catalog, MediaService media) {
        this.catalog = catalog;
        this.media = media;
    }

    public record CategoryRequest(@NotBlank @Size(max = 40) String id, @NotBlank @Size(max = 60) String name,
                                  String parentId, @Size(max = 40) String icon, int sortOrder) { }

    // ---------------- public ----------------

    @GetMapping("/categories")
    public List<CatalogService.CategoryNode> categories() {
        return catalog.categoryTree();
    }

    @GetMapping("/tags")
    public List<String> tags() {
        return catalog.tags();
    }

    @GetMapping("/quizzes/{id}")
    public CatalogService.QuizSummary quiz(@PathVariable String id) {
        return catalog.publicSummary(id);
    }

    // ---------------- admin ----------------

    @GetMapping("/admin/quizzes")
    public Page<CatalogService.QuizSummary> list(@RequestParam(required = false) String status,
                                                 @RequestParam(required = false) String q,
                                                 @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        return catalog.search(status, q, page, size);
    }

    @GetMapping("/admin/quizzes/{id}")
    public Quiz full(@PathVariable String id) {
        Quiz q = catalog.get(id);
        q.setPendingEvents(null);
        return q;
    }

    @PostMapping("/admin/quizzes")
    @ResponseStatus(HttpStatus.CREATED)
    public Quiz create(@RequestBody Quiz quiz) {
        return strip(catalog.create(quiz));
    }

    @PutMapping("/admin/quizzes/{id}")
    public Quiz update(@PathVariable String id, @RequestBody Quiz quiz) {
        return strip(catalog.update(id, quiz));
    }

    @PostMapping("/admin/quizzes/{id}/publish")
    public Quiz publish(@PathVariable String id) {
        return strip(catalog.publish(id));
    }

    @PostMapping("/admin/quizzes/{id}/archive")
    public Quiz archive(@PathVariable String id) {
        return strip(catalog.archive(id));
    }

    @DeleteMapping("/admin/quizzes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        catalog.deleteDraft(id);
    }

    @PostMapping("/admin/categories")
    public Category saveCategory(@Valid @RequestBody CategoryRequest r) {
        return catalog.saveCategory(new Category(r.id(), r.name(), blankToNull(r.parentId()), r.icon(), r.sortOrder()));
    }

    @DeleteMapping("/admin/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCategory(@PathVariable String id) {
        catalog.deleteCategory(id);
    }

    @PostMapping(value = "/admin/media", consumes = "multipart/form-data")
    public Map<String, String> upload(@RequestParam("file") MultipartFile file) {
        return Map.of("url", media.upload(file));
    }

    @GetMapping("/admin/stats")
    public Map<String, Long> stats() {
        return catalog.stats();
    }

    private static Quiz strip(Quiz q) {
        q.setPendingEvents(null);
        return q;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
