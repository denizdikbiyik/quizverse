package com.quizverse.attempt.grading;

import com.fasterxml.jackson.databind.JsonNode;

import java.text.Normalizer;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Server-side grading of all 13 question types. Pure function of (question incl. answer key, user answer):
 * easy to unit test, and the answer key never has to leave the backend.
 */
public final class Grader {

    private static final Locale TR = Locale.forLanguageTag("tr");

    public record Grade(double earned, double max, boolean correct, boolean manual) { }

    private Grader() {
    }

    public static Grade grade(JsonNode q, JsonNode answer, String attemptId) {
        double max = q.path("points").asDouble(10);
        String type = q.path("type").asText();
        boolean empty = answer == null || answer.isNull() || answer.isMissingNode() || answer.isEmpty();
        if ("ESSAY".equals(type)) {
            return new Grade(0, max, false, true);
        }
        if (empty) {
            return new Grade(0, max, false, false);
        }
        double fraction = switch (type) {
            case "SINGLE_CHOICE", "IMAGE_CHOICE" -> single(q, answer);
            case "MULTIPLE_CHOICE" -> multiple(q, answer);
            case "TRUE_FALSE" -> answer.path("value").isBoolean()
                    && answer.path("value").asBoolean() == q.path("correctBoolean").asBoolean() ? 1 : 0;
            case "SHORT_TEXT" -> textMatches(answer.path("text").asText(""), q.path("acceptedAnswers")) ? 1 : 0;
            case "FILL_BLANKS" -> blanks(q, answer);
            case "NUMERIC" -> numeric(q, answer);
            case "SLIDER" -> slider(q, answer);
            case "MATCHING" -> matching(q, answer, attemptId);
            case "ORDERING" -> ordering(q, answer, attemptId);
            case "CATEGORIZE" -> categorize(q, answer);
            case "HOTSPOT" -> hotspot(q, answer);
            default -> 0;
        };
        double earned;
        if (fraction < 0) {
            earned = -Math.abs(q.path("negativePoints").asDouble(0)); // wrong single-choice with negative marking
        } else {
            earned = round2(max * Math.min(1, fraction));
        }
        return new Grade(earned, max, fraction >= 0.999, false);
    }

    /** returns 1 (correct), -1 (wrong, negative marking may apply) */
    private static double single(JsonNode q, JsonNode a) {
        String chosen = a.path("optionId").asText(null);
        return chosen != null && chosen.equals(q.path("correctOptionIds").path(0).asText()) ? 1 : -1;
    }

    private static double multiple(JsonNode q, JsonNode a) {
        Set<String> correct = strings(q.path("correctOptionIds"));
        Set<String> chosen = strings(a.path("optionIds"));
        if (correct.isEmpty()) return 0;
        long hits = chosen.stream().filter(correct::contains).count();
        long misses = chosen.size() - hits;
        return Math.max(0, (hits - misses) / (double) correct.size());
    }

    private static double blanks(JsonNode q, JsonNode a) {
        JsonNode blanks = q.path("blanks");
        if (blanks.isEmpty()) return 0;
        int ok = 0;
        for (JsonNode b : blanks) {
            String given = a.path("blanks").path(b.path("id").asText()).asText("");
            if (textMatches(given, b.path("acceptedAnswers"))) ok++;
        }
        return ok / (double) blanks.size();
    }

    private static double numeric(JsonNode q, JsonNode a) {
        if (!a.path("value").isNumber()) return 0;
        double tol = q.path("tolerance").asDouble(0);
        return Math.abs(a.path("value").asDouble() - q.path("numericAnswer").asDouble()) <= tol + 1e-9 ? 1 : 0;
    }

    /** Full points within tolerance, otherwise linear decay reaching 0 at 25% of the range. */
    private static double slider(JsonNode q, JsonNode a) {
        if (!a.path("value").isNumber()) return 0;
        double diff = Math.abs(a.path("value").asDouble() - q.path("sliderAnswer").asDouble());
        double tol = q.path("tolerance").asDouble(0);
        if (diff <= tol + 1e-9) return 1;
        double range = q.path("sliderMax").asDouble() - q.path("sliderMin").asDouble();
        double zeroAt = Math.max(range * 0.25, 1e-9);
        return Math.max(0, 1 - diff / zeroAt);
    }

    /** answer.pairs: { leftPairId: chosenRightToken } — correct when the token belongs to the same pair. */
    private static double matching(JsonNode q, JsonNode a, String attemptId) {
        JsonNode pairs = q.path("pairs");
        if (pairs.isEmpty()) return 0;
        int ok = 0;
        for (JsonNode p : pairs) {
            String id = p.path("id").asText();
            if (QuestionSanitizer.token(attemptId, id).equals(a.path("pairs").path(id).asText(null))) ok++;
        }
        return ok / (double) pairs.size();
    }

    private static double ordering(JsonNode q, JsonNode a, String attemptId) {
        JsonNode items = q.path("items");
        JsonNode order = a.path("order");
        if (items.isEmpty() || !order.isArray()) return 0;
        int ok = 0;
        for (int i = 0; i < items.size(); i++) {
            String expected = QuestionSanitizer.token(attemptId, items.get(i).path("id").asText());
            if (expected.equals(order.path(i).asText(null))) ok++;
        }
        return ok / (double) items.size();
    }

    private static double categorize(JsonNode q, JsonNode a) {
        JsonNode items = q.path("items");
        if (items.isEmpty()) return 0;
        int ok = 0;
        for (JsonNode it : items) {
            String chosen = a.path("assignments").path(it.path("id").asText()).asText(null);
            if (it.path("bucketId").asText().equals(chosen)) ok++;
        }
        return ok / (double) items.size();
    }

    private static double hotspot(JsonNode q, JsonNode a) {
        if (!a.path("x").isNumber() || !a.path("y").isNumber()) return 0;
        double x = a.path("x").asDouble(), y = a.path("y").asDouble();
        JsonNode h = q.path("hotspot");
        double hx = h.path("x").asDouble(), hy = h.path("y").asDouble();
        return x >= hx && x <= hx + h.path("width").asDouble() && y >= hy && y <= hy + h.path("height").asDouble() ? 1 : 0;
    }

    // ------------------------------------------------------------- text helpers

    /** Case/space/diacritic-insensitive comparison with small typo tolerance (Levenshtein). */
    public static boolean textMatches(String given, JsonNode accepted) {
        String g = normalize(given);
        if (g.isEmpty()) return false;
        for (JsonNode acc : accepted) {
            String expected = normalize(acc.asText());
            if (g.equals(expected)) return true;
            int allowed = expected.length() >= 10 ? 2 : expected.length() >= 5 ? 1 : 0;
            if (allowed > 0 && levenshtein(g, expected) <= allowed) return true;
        }
        return false;
    }

    public static String normalize(String s) {
        if (s == null) return "";
        String lower = s.trim().toLowerCase(TR).replace('ı', 'i');
        String noMarks = Normalizer.normalize(lower, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return noMarks.replaceAll("[^\\p{L}\\p{N} .]", "").replaceAll("\\s+", " ").trim();
    }

    static int levenshtein(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[b.length()];
    }

    private static Set<String> strings(JsonNode arr) {
        Set<String> s = new HashSet<>();
        if (arr != null && arr.isArray()) arr.forEach(n -> s.add(n.asText()));
        return s;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
