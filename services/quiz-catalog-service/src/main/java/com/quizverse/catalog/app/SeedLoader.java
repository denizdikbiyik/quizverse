package com.quizverse.catalog.app;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quizverse.catalog.domain.Category;
import com.quizverse.catalog.domain.CategoryRepository;
import com.quizverse.catalog.domain.Question;
import com.quizverse.catalog.domain.Quiz;
import com.quizverse.catalog.domain.QuizRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Loads demo categories and quizzes (all 13 question types + audio/video) and publishes them.
 * Incremental: only categories/quizzes that do not exist yet are inserted, so new seed content also reaches
 * an already running installation, while quizzes edited by an admin are never overwritten.
 */
@Component
@ConditionalOnProperty(name = "quiz.seed.enabled", havingValue = "true")
public class SeedLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SeedLoader.class);
    private static final String MEDIA_PLACEHOLDER = "{{MEDIA}}";
    private static final Map<String, String> SEED_MEDIA = Map.of(
            "nota-la-440.wav", "audio/wav",
            "kareler.mp4", "video/mp4");

    record Seed(List<Category> categories, List<Quiz> quizzes) { }

    private final CategoryRepository categories;
    private final QuizRepository quizzes;
    private final CatalogService catalog;
    private final MediaService media;
    private final ObjectMapper mapper;

    public SeedLoader(CategoryRepository categories, QuizRepository quizzes, CatalogService catalog, MediaService media,
                      ObjectMapper mapper) {
        this.categories = categories;
        this.quizzes = quizzes;
        this.catalog = catalog;
        this.media = media;
        this.mapper = mapper;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        uploadSeedMedia();
        try (InputStream in = new ClassPathResource("seed/catalog-seed.json").getInputStream()) {
            Seed seed = mapper.readValue(in, Seed.class);
            int newCategories = 0;
            for (Category c : seed.categories()) {
                if (!categories.existsById(c.getId())) {
                    categories.save(c);
                    newCategories++;
                }
            }
            int newQuizzes = 0;
            for (Quiz q : seed.quizzes()) {
                if (quizzes.existsById(q.getId())) {
                    continue;
                }
                resolveMediaUrls(q);
                q.setStatus(Quiz.Status.DRAFT);
                q.setCreatedAt(Instant.now());
                q.setUpdatedAt(Instant.now());
                quizzes.save(q);
                catalog.publish(q.getId());
                newQuizzes++;
            }
            if (newCategories + newQuizzes > 0) {
                log.info("Seeded {} new categories and {} new quizzes", newCategories, newQuizzes);
            }
        }
    }

    private void resolveMediaUrls(Quiz q) {
        for (Question question : q.getQuestions()) {
            Question.Media m = question.getMedia();
            if (m != null && m.url() != null && m.url().startsWith(MEDIA_PLACEHOLDER)) {
                question.setMedia(new Question.Media(m.type(), m.url().replace(MEDIA_PLACEHOLDER, media.publicUrl())));
            }
        }
    }

    private void uploadSeedMedia() {
        media.ensureBucket(); // runners execute before ApplicationReadyEvent
        SEED_MEDIA.forEach((name, type) -> {
            try (InputStream in = new ClassPathResource("seed/media/" + name).getInputStream()) {
                media.putIfAbsent(name, in.readAllBytes(), type);
            } catch (Exception e) {
                log.warn("Seed media {} could not be uploaded: {}", name, e.getMessage());
            }
        });
    }
}
