package com.quizverse.catalog.app;

import com.quizverse.catalog.domain.Quiz;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Outbox relay for the MongoDB-based catalog: events are stored inside the Quiz document
 * (atomic with the state change) and removed with $pull once Kafka acknowledged them.
 */
@Component
public class MongoOutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(MongoOutboxRelay.class);
    private final MongoTemplate mongo;
    private final KafkaTemplate<String, String> kafka;

    public MongoOutboxRelay(MongoTemplate mongo, KafkaTemplate<String, String> kafka) {
        this.mongo = mongo;
        this.kafka = kafka;
    }

    @Scheduled(fixedDelayString = "${quiz.outbox.poll-ms:500}")
    public void relay() {
        try {
            List<Quiz> withEvents = mongo.find(Query.query(Criteria.where("pendingEvents.0").exists(true)).limit(50), Quiz.class);
            for (Quiz quiz : withEvents) {
                for (Quiz.PendingEvent e : quiz.getPendingEvents()) {
                    kafka.send(e.topic(), quiz.getId(), e.json()).get(10, TimeUnit.SECONDS);
                    mongo.updateFirst(Query.query(Criteria.where("_id").is(quiz.getId())),
                            new Update().pull("pendingEvents", new Document("eventId", e.eventId())), Quiz.class);
                }
            }
        } catch (Exception ex) {
            log.warn("Mongo outbox relay failed, will retry: {}", ex.getMessage());
        }
    }
}
