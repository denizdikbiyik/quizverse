package com.quizverse.discovery.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.quizverse.discovery.es.EsClient;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Query side: search with filters, popular/new lists and the interest-based "For you" feed. */
@Service
public class DiscoveryQueries {

    public record Filters(String q, String categoryId, String subcategoryId, List<String> tags, String difficulty,
                          Integer maxCost, String sort, int page, int size) { }

    public record Result(List<JsonNode> items, long total, int page, int size) { }

    private final EsClient es;
    private final ObjectMapper mapper;

    public DiscoveryQueries(EsClient es) {
        this.es = es;
        this.mapper = es.mapper();
    }

    public Result search(Filters f) {
        ObjectNode bool = mapper.createObjectNode();
        ArrayNode filter = bool.putArray("filter");
        filter.addObject().putObject("term").put("status", "PUBLISHED");
        if (notBlank(f.categoryId())) filter.addObject().putObject("term").put("categoryId", f.categoryId());
        if (notBlank(f.subcategoryId())) filter.addObject().putObject("term").put("subcategoryId", f.subcategoryId());
        if (notBlank(f.difficulty())) filter.addObject().putObject("term").put("difficulty", f.difficulty());
        if (f.tags() != null && !f.tags().isEmpty()) {
            ArrayNode t = filter.addObject().putObject("terms").putArray("tags");
            f.tags().forEach(t::add);
        }
        if (f.maxCost() != null) filter.addObject().putObject("range").putObject("creditCost").put("lte", f.maxCost());
        if (notBlank(f.q())) {
            ObjectNode mm = bool.putArray("must").addObject().putObject("multi_match");
            mm.put("query", f.q());
            mm.putArray("fields").add("title^3").add("description").add("tags^2").add("categoryName").add("subcategoryName");
            mm.put("fuzziness", "AUTO");
        }
        ObjectNode body = mapper.createObjectNode();
        body.putObject("query").set("bool", bool);
        body.put("from", f.page() * f.size()).put("size", f.size());
        ArrayNode sort = body.putArray("sort");
        switch (f.sort() == null ? (notBlank(f.q()) ? "relevance" : "popular") : f.sort()) {
            case "new" -> sort.addObject().put("publishedAt", "desc");
            case "rating" -> sort.addObject().set("ratingAvg", mapper.createObjectNode().put("order", "desc").put("missing", "_last").put("unmapped_type", "float"));
            case "popular" -> sort.addObject().set("popularity", mapper.createObjectNode().put("order", "desc").put("missing", "_last").put("unmapped_type", "integer"));
            default -> sort.add("_score");
        }
        return execute(body, f.page(), f.size());
    }

    /** Interest-based ranking: tag overlap boosts, plus popularity and recency (function_score). */
    public Result forYou(String userId, int page, int size) {
        List<String> tags = new ArrayList<>();
        try {
            JsonNode doc = es.request("GET", "/" + IndexSetup.INTERESTS + "/_doc/" + userId, null);
            doc.path("_source").path("tags").forEach(t -> tags.add(t.asText()));
        } catch (HttpClientErrorException.NotFound ignored) {
            // no interests yet
        }
        if (tags.isEmpty()) {
            return search(new Filters(null, null, null, null, null, null, "popular", page, size));
        }
        ObjectNode body = mapper.createObjectNode();
        ObjectNode fs = body.putObject("query").putObject("function_score");
        ObjectNode bool = fs.putObject("query").putObject("bool");
        ArrayNode filter = bool.putArray("filter");
        filter.addObject().putObject("term").put("status", "PUBLISHED");
        // only quizzes that share at least one interest tag; more shared tags -> higher score
        ArrayNode tagArr = filter.addObject().putObject("terms").putArray("tags");
        tags.forEach(tagArr::add);
        ArrayNode should = bool.putArray("should");
        tags.forEach(tag -> should.addObject().putObject("term").putObject("tags").put("value", tag).put("boost", 3.0));
        ArrayNode functions = fs.putArray("functions");
        functions.addObject().set("field_value_factor", mapper.valueToTree(
                Map.of("field", "popularity", "modifier", "log1p", "missing", 0, "factor", 0.5)));
        functions.addObject().set("gauss", mapper.valueToTree(
                Map.of("publishedAt", Map.of("origin", "now", "scale", "30d", "decay", 0.5))));
        fs.put("score_mode", "sum").put("boost_mode", "sum");
        body.put("from", page * size).put("size", size);
        Result r = execute(body, page, size);
        if (r.total() == 0) {
            // nothing matches the interests yet -> fall back to popular quizzes
            return search(new Filters(null, null, null, null, null, null, "popular", page, size));
        }
        return new Result(r.items(), r.total(), page, size);
    }

    private Result execute(ObjectNode body, int page, int size) {
        JsonNode res = es.request("POST", "/" + IndexSetup.QUIZZES + "/_search", body.toString());
        List<JsonNode> items = new ArrayList<>();
        res.path("hits").path("hits").forEach(h -> items.add(h.path("_source")));
        return new Result(items, res.path("hits").path("total").path("value").asLong(), page, size);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
