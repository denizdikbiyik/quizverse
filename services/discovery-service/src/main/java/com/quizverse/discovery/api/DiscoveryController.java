package com.quizverse.discovery.api;

import com.quizverse.chassis.security.CurrentUser;
import com.quizverse.chassis.web.ApiException;
import com.quizverse.discovery.app.DiscoveryQueries;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/discovery")
public class DiscoveryController {

    private static final Set<String> SORTS = Set.of("relevance", "popular", "new", "rating");
    private final DiscoveryQueries queries;

    public DiscoveryController(DiscoveryQueries queries) {
        this.queries = queries;
    }

    @GetMapping("/search")
    public DiscoveryQueries.Result search(@RequestParam(required = false) String q,
                                          @RequestParam(required = false) String categoryId,
                                          @RequestParam(required = false) String subcategoryId,
                                          @RequestParam(required = false) String tags,
                                          @RequestParam(required = false) String difficulty,
                                          @RequestParam(required = false) Integer maxCost,
                                          @RequestParam(required = false) String sort,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size) {
        if (sort != null && !SORTS.contains(sort)) {
            throw ApiException.badRequest("INVALID_SORT", "sort: relevance | popular | new | rating");
        }
        if (q != null && q.length() > 100) {
            throw ApiException.badRequest("QUERY_TOO_LONG", "Arama metni en fazla 100 karakter");
        }
        List<String> tagList = tags == null || tags.isBlank() ? List.of()
                : Arrays.stream(tags.split(",")).map(String::trim).filter(t -> !t.isEmpty()).limit(10).toList();
        return queries.search(new DiscoveryQueries.Filters(q, categoryId, subcategoryId, tagList, difficulty, maxCost,
                sort, Math.max(page, 0), Math.min(Math.max(size, 1), 50)));
    }

    @GetMapping("/popular")
    public DiscoveryQueries.Result popular(@RequestParam(defaultValue = "10") int size) {
        return queries.search(new DiscoveryQueries.Filters(null, null, null, null, null, null, "popular", 0, Math.min(size, 50)));
    }

    @GetMapping("/for-you")
    public DiscoveryQueries.Result forYou(@RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "10") int size) {
        return queries.forYou(CurrentUser.id(), Math.max(page, 0), Math.min(Math.max(size, 1), 50));
    }
}
