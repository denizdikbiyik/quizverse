package com.quizverse.catalog.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Publishing rules of a quiz: boundary values and one negative case per question type. */
@DisplayName("Quiz validator — boundaries and question types")
class QuizValidatorBoundaryTest {

    static Question trueFalse(String id) {
        Question q = new Question();
        q.setId(id);
        q.setType(QuestionType.TRUE_FALSE);
        q.setPrompt("Dünya düzdür?");
        q.setCorrectBoolean(false);
        return q;
    }

    static Quiz quiz(int duration, int credit, Question... questions) {
        Quiz quiz = new Quiz();
        quiz.setTitle("Deneme");
        quiz.setCategoryId("bilim");
        quiz.setDurationSeconds(duration);
        quiz.setCreditCost(credit);
        quiz.setQuestions(List.of(questions));
        return quiz;
    }

    static List<String> errorsOf(Question q) {
        return QuizValidator.validate(quiz(300, 1, q));
    }

    static boolean has(List<String> errors, String part) {
        return errors.stream().anyMatch(e -> e.contains(part));
    }

    @ParameterizedTest(name = "duration {0}s -> valid={1}")
    @CsvSource({ "29, false", "30, true", "7200, true", "7201, false" })
    @DisplayName("Duration must be 30 s .. 2 h")
    void duration(int seconds, boolean valid) {
        assertEquals(valid, QuizValidator.validate(quiz(seconds, 1, trueFalse("1"))).isEmpty());
    }

    @ParameterizedTest(name = "credit cost {0} -> valid={1}")
    @CsvSource({ "-1, false", "0, true", "50, true", "51, false" })
    @DisplayName("Credit cost must be 0 .. 50")
    void creditCost(int credit, boolean valid) {
        assertEquals(valid, QuizValidator.validate(quiz(300, credit, trueFalse("1"))).isEmpty());
    }

    @Test
    @DisplayName("Missing title, category and questions are all reported at once")
    void emptyQuiz() {
        List<String> errors = QuizValidator.validate(new Quiz());
        assertTrue(has(errors, "Başlık zorunlu"));
        assertTrue(has(errors, "Kategori zorunlu"));
        assertTrue(has(errors, "En az bir soru"));
    }

    @Test
    @DisplayName("Question ids must be unique")
    void duplicateIds() {
        assertTrue(has(QuizValidator.validate(quiz(300, 1, trueFalse("1"), trueFalse("1"))), "benzersiz id"));
    }

    @Test
    @DisplayName("Points must be positive (0 is invalid)")
    void zeroPoints() {
        Question q = trueFalse("1");
        q.setPoints(0);
        assertTrue(has(errorsOf(q), "puan pozitif"));
    }

    @Test
    void trueFalseNeedsAnswer() {
        Question q = trueFalse("1");
        q.setCorrectBoolean(null);
        assertTrue(has(errorsOf(q), "doğru/yanlış cevabı"));
    }

    @Test
    @DisplayName("Correct option id must exist among the options")
    void correctOptionMustExist() {
        Question q = new Question();
        q.setId("1");
        q.setType(QuestionType.MULTIPLE_CHOICE);
        q.setPrompt("?");
        q.setOptions(List.of(new Question.Option("a", "A", null), new Question.Option("b", "B", null)));
        q.setCorrectOptionIds(List.of("a", "z"));
        assertTrue(has(errorsOf(q), "doğru şık id'si şıklarda yok"));
    }

    @Test
    @DisplayName("Image choice: every option needs an image")
    void imageChoiceNeedsImages() {
        Question q = new Question();
        q.setId("1");
        q.setType(QuestionType.IMAGE_CHOICE);
        q.setPrompt("?");
        q.setOptions(List.of(new Question.Option("a", "A", "https://x/a.png"), new Question.Option("b", "B", null)));
        q.setCorrectOptionIds(List.of("a"));
        assertTrue(has(errorsOf(q), "tüm şıklarda görsel"));
    }

    @Test
    @DisplayName("Fill in the blanks: every blank must appear in the text as {{id}} and have an answer")
    void fillBlanks() {
        Question q = new Question();
        q.setId("1");
        q.setType(QuestionType.FILL_BLANKS);
        q.setPrompt("İstanbul {{b1}} yılında fethedildi.");
        q.setBlanks(List.of(new Question.Blank("b1", List.of("1453")), new Question.Blank("b2", List.of())));
        List<String> errors = errorsOf(q);
        assertTrue(has(errors, "{{b2}} yok"));
        assertTrue(has(errors, "boşluk b2 cevapsız"));
        assertEquals(2, errors.size());
    }

    @ParameterizedTest(name = "slider [{0}, {1}] answer {2} -> valid={3}")
    @CsvSource({
            "0, 100, 0,   true",     // answer on the lower boundary
            "0, 100, 100, true",     // answer on the upper boundary
            "0, 100, 101, false",
            "0, 100, -1,  false",
            "50, 50, 50,  false",    // min must be < max
            "60, 50, 55,  false"
    })
    void slider(double min, double max, double answer, boolean valid) {
        Question q = new Question();
        q.setId("1");
        q.setType(QuestionType.SLIDER);
        q.setPrompt("?");
        q.setSliderMin(min);
        q.setSliderMax(max);
        q.setSliderAnswer(answer);
        assertEquals(valid, errorsOf(q).isEmpty());
    }

    @Test
    @DisplayName("Categorize: every item must belong to an existing bucket")
    void categorize() {
        Question q = new Question();
        q.setId("1");
        q.setType(QuestionType.CATEGORIZE);
        q.setPrompt("?");
        q.setBuckets(List.of(new Question.Bucket("m", "Memeli"), new Question.Bucket("k", "Kuş")));
        q.setItems(List.of(new Question.Item("i1", "Kartal", "k"), new Question.Item("i2", "Balina", "x")));
        assertTrue(has(errorsOf(q), "geçerli bir gruba"));
    }

    @ParameterizedTest(name = "hotspot ({0},{1},{2},{3}) -> valid={4}")
    @CsvSource({
            "0,   0,   1,   1,   true",    // the whole image
            "0.5, 0.5, 0.5, 0.5, true",    // touches the right/bottom edge
            "0.6, 0,   0.5, 0.5, false",   // runs over the right edge
            "0,   0,   0,   0.5, false",   // zero width
            "-0.1, 0,  0.5, 0.5, false"
    })
    void hotspot(double x, double y, double w, double h, boolean valid) {
        Question q = new Question();
        q.setId("1");
        q.setType(QuestionType.HOTSPOT);
        q.setPrompt("?");
        q.setMedia(new Question.Media("IMAGE", "https://x/map.png"));
        q.setHotspot(new Question.Hotspot(x, y, w, h));
        assertEquals(valid, errorsOf(q).isEmpty());
    }

    @Test
    @DisplayName("Essay needs no answer key (graded manually)")
    void essay() {
        Question q = new Question();
        q.setId("1");
        q.setType(QuestionType.ESSAY);
        q.setPrompt("Mikroservislerin avantajlarını anlatın.");
        assertTrue(errorsOf(q).isEmpty());
    }

    @Test
    @DisplayName("Matching and ordering need at least two entries")
    void matchingOrdering() {
        Question m = new Question();
        m.setId("1");
        m.setType(QuestionType.MATCHING);
        m.setPrompt("?");
        m.setPairs(List.of(new Question.Pair("p1", "TR", "Ankara")));
        assertTrue(has(errorsOf(m), "en az 2 eşleşme"));
        Question o = new Question();
        o.setId("1");
        o.setType(QuestionType.ORDERING);
        o.setPrompt("?");
        o.setItems(List.of(new Question.Item("i1", "A", null)));
        assertTrue(has(errorsOf(o), "en az 2 öğe"));
    }
}
