package com.quizverse.discovery.app;

import com.quizverse.discovery.es.EsClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.stereotype.Component;

/** Creates the CQRS read-model indices with explicit mappings (Turkish analyzer for full-text). */
@Component
public class IndexSetup {

    private static final Logger log = LoggerFactory.getLogger(IndexSetup.class);
    public static final String QUIZZES = "quizzes";
    public static final String INTERESTS = "user-interests";
    public static final String PROCESSED = "discovery-processed-events";

    private final EsClient es;
    private final KafkaListenerEndpointRegistry listeners;

    public IndexSetup(EsClient es, KafkaListenerEndpointRegistry listeners) {
        this.es = es;
        this.listeners = listeners;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void init() {
        for (int attempt = 1; attempt <= 30; attempt++) {
            try {
                create(QUIZZES, """
                        {"mappings":{"properties":{
                          "id":{"type":"keyword"},
                          "title":{"type":"text","analyzer":"turkish","fields":{"raw":{"type":"keyword"}}},
                          "description":{"type":"text","analyzer":"turkish"},
                          "categoryId":{"type":"keyword"},"categoryName":{"type":"keyword"},
                          "subcategoryId":{"type":"keyword"},"subcategoryName":{"type":"keyword"},
                          "tags":{"type":"keyword"},"difficulty":{"type":"keyword"},"status":{"type":"keyword"},
                          "durationSeconds":{"type":"integer"},"creditCost":{"type":"integer"},
                          "questionCount":{"type":"integer"},"maxScore":{"type":"float"},
                          "questionTypes":{"type":"keyword"},
                          "popularity":{"type":"integer"},"ratingAvg":{"type":"float"},"ratingCount":{"type":"integer"},"coverImageUrl":{"type":"keyword","index":false},
                          "publishedAt":{"type":"date"}}}}""");
                // indices created by an older version lack fields added later: adding new fields to a mapping is allowed
                es.request("PUT", "/" + QUIZZES + "/_mapping", """
                        {"properties":{"ratingAvg":{"type":"float"},"ratingCount":{"type":"integer"}}}""");
                create(INTERESTS, """
                        {"mappings":{"properties":{"userId":{"type":"keyword"},"tags":{"type":"keyword"}}}}""");
                create(PROCESSED, """
                        {"mappings":{"properties":{"at":{"type":"date"}}}}""");
                // consumers start only now, so documents never land in auto-created indices with wrong mappings
                listeners.getListenerContainers().forEach(c -> c.start());
                return;
            } catch (Exception e) {
                log.info("Elasticsearch not ready ({}), retry {}/30", e.getMessage(), attempt);
                try {
                    Thread.sleep(2000);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
        log.error("Elasticsearch indices could not be created");
    }

    private void create(String index, String mapping) {
        if (!es.exists("/" + index)) {
            es.request("PUT", "/" + index, mapping);
            log.info("Created index {}", index);
        }
    }
}
