package com.quizverse.catalog.domain;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class QuizValidatorTest {

    record Seed(List<Category> categories, List<Quiz> quizzes) { }

    @Test
    void allSeedQuizzesAreValid() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/seed/catalog-seed.json")) {
            Seed seed = new ObjectMapper().findAndRegisterModules().readValue(in, Seed.class);
            assertThat(seed.quizzes()).hasSize(9);
            for (Quiz q : seed.quizzes()) {
                assertThat(QuizValidator.validate(q)).as(q.getTitle()).isEmpty();
            }
        }
    }

    @Test
    void detectsMissingAnswerKeyAndBadHotspot() {
        Quiz quiz = new Quiz();
        quiz.setTitle("T");
        quiz.setCategoryId("bilim");
        Question single = new Question();
        single.setId("1");
        single.setType(QuestionType.SINGLE_CHOICE);
        single.setPrompt("?");
        single.setOptions(List.of(new Question.Option("a", "A", null), new Question.Option("b", "B", null)));
        Question hot = new Question();
        hot.setId("2");
        hot.setType(QuestionType.HOTSPOT);
        hot.setPrompt("?");
        hot.setHotspot(new Question.Hotspot(0.9, 0.9, 0.5, 0.5));
        quiz.setQuestions(List.of(single, hot));
        List<String> errors = QuizValidator.validate(quiz);
        assertThat(errors).anyMatch(e -> e.contains("tam olarak 1 doğru şık"));
        assertThat(errors).anyMatch(e -> e.contains("görsel zorunlu"));
        assertThat(errors).anyMatch(e -> e.contains("işaret bölgesi"));
    }
}
