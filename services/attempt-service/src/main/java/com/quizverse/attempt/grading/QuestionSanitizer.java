package com.quizverse.attempt.grading;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Random;

/**
 * Produces the client-safe view of questions: answer-key fields are removed and questions/options/items
 * are shuffled deterministically per attempt (same order on every reload, different between attempts).
 */
public final class QuestionSanitizer {

    private static final List<String> SECRET_FIELDS = List.of("correctOptionIds", "correctBoolean", "acceptedAnswers",
            "numericAnswer", "tolerance", "sliderAnswer", "hotspot", "explanation");

    private QuestionSanitizer() {
    }

    public static ArrayNode sanitize(JsonNode questions, String attemptId) {
        Random rnd = new Random(attemptId.hashCode());
        List<JsonNode> list = new ArrayList<>();
        questions.forEach(list::add);
        Collections.shuffle(list, rnd);
        ArrayNode out = JsonNodeFactory.instance.arrayNode();
        for (JsonNode q : list) {
            out.add(sanitizeOne(q, rnd, attemptId));
        }
        return out;
    }

    /** Opaque per-attempt id so that ids of matching "right" items / ordering items reveal nothing. */
    public static String token(String attemptId, String id) {
        return "t" + Integer.toHexString(Objects.hash(attemptId, id));
    }

    static ObjectNode sanitizeOne(JsonNode original, Random rnd, String attemptId) {
        ObjectNode q = original.deepCopy();
        SECRET_FIELDS.forEach(q::remove);
        String type = q.path("type").asText();

        if (q.has("blanks")) {
            ArrayNode blanks = JsonNodeFactory.instance.arrayNode();
            q.path("blanks").forEach(b -> blanks.addObject().put("id", b.path("id").asText()));
            q.set("blanks", blanks);
        }
        if (type.equals("SINGLE_CHOICE") || type.equals("MULTIPLE_CHOICE") || type.equals("IMAGE_CHOICE")) {
            q.set("options", shuffled(q.path("options"), rnd));
        }
        if (type.equals("ORDERING") || type.equals("CATEGORIZE")) {
            // ORDERING ids are tokenized: authored ids (i1, i2, ...) would otherwise reveal the correct order
            boolean tokenize = type.equals("ORDERING");
            ArrayNode items = JsonNodeFactory.instance.arrayNode();
            q.path("items").forEach(it -> {
                String id = it.path("id").asText();
                items.addObject().put("id", tokenize ? token(attemptId, id) : id).put("text", it.path("text").asText());
            });
            q.set("items", shuffled(items, rnd));
        }
        if (type.equals("MATCHING")) {
            ArrayNode lefts = JsonNodeFactory.instance.arrayNode();
            ArrayNode rights = JsonNodeFactory.instance.arrayNode();
            q.path("pairs").forEach(p -> {
                lefts.addObject().put("id", p.path("id").asText()).put("text", p.path("left").asText());
                rights.addObject().put("id", token(attemptId, p.path("id").asText())).put("text", p.path("right").asText());
            });
            q.remove("pairs");
            q.set("lefts", lefts);
            q.set("rights", shuffled(rights, rnd));
        }
        q.put("multipleAnswers", type.equals("MULTIPLE_CHOICE"));
        return q;
    }

    /**
     * Full question (incl. answer key) for the results screen, with the per-attempt tokens added so the
     * client can map the user's answer (which uses tokens) back to authored items.
     */
    public static ObjectNode withPublicTokens(JsonNode original, String attemptId) {
        ObjectNode q = original.deepCopy();
        if (q.path("pairs").isArray()) {
            q.path("pairs").forEach(p -> ((ObjectNode) p).put("token", token(attemptId, p.path("id").asText())));
        }
        if ("ORDERING".equals(q.path("type").asText()) && q.path("items").isArray()) {
            q.path("items").forEach(it -> ((ObjectNode) it).put("token", token(attemptId, it.path("id").asText())));
        }
        return q;
    }

    private static ArrayNode shuffled(JsonNode arr, Random rnd) {
        List<JsonNode> l = new ArrayList<>();
        arr.forEach(l::add);
        Collections.shuffle(l, rnd);
        ArrayNode out = JsonNodeFactory.instance.arrayNode();
        l.forEach(out::add);
        return out;
    }
}
