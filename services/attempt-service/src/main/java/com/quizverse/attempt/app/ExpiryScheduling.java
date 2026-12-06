package com.quizverse.attempt.app;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Delayed auto-submit with RabbitMQ: a message with per-message TTL waits in "attempt.expiry.wait";
 * when it expires it is dead-lettered to "attempt.expiry.due" and the attempt is graded even if the
 * user never comes back. (A periodic sweeper in AttemptService covers RabbitMQ outages and the
 * head-of-line limitation of per-message TTL.)
 */
@Component
public class ExpiryScheduling {

    public static final String WAIT_QUEUE = "attempt.expiry.wait";
    public static final String DUE_QUEUE = "attempt.expiry.due";
    public static final String DLX = "attempt.expiry.dlx";

    private static final Logger log = LoggerFactory.getLogger(ExpiryScheduling.class);
    private final RabbitTemplate rabbit;
    private final AttemptService attempts;

    public ExpiryScheduling(RabbitTemplate rabbit, @Lazy AttemptService attempts) {
        this.rabbit = rabbit;
        this.attempts = attempts;
    }

    /** Schedules the expiry message after the surrounding DB transaction commits. */
    public void scheduleAfterCommit(UUID attemptId, Instant deadline) {
        Runnable send = () -> {
            long ttl = Math.max(0, Duration.between(Instant.now(), deadline).toMillis()) + 500;
            try {
                rabbit.convertAndSend("", WAIT_QUEUE, attemptId.toString(), m -> {
                    m.getMessageProperties().setExpiration(Long.toString(ttl));
                    return m;
                });
            } catch (Exception e) {
                log.warn("Could not schedule expiry for {} (sweeper will handle it): {}", attemptId, e.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }

    @RabbitListener(queues = DUE_QUEUE)
    public void onDue(String attemptId) {
        attempts.expireIfOverdue(UUID.fromString(attemptId));
    }

    @Configuration
    static class Topology {
        @Bean
        Queue waitQueue() {
            return QueueBuilder.durable(WAIT_QUEUE)
                    .withArgument("x-dead-letter-exchange", DLX)
                    .withArgument("x-dead-letter-routing-key", "due")
                    .build();
        }

        @Bean
        Queue dueQueue() {
            return QueueBuilder.durable(DUE_QUEUE).build();
        }

        @Bean
        DirectExchange dlx() {
            return new DirectExchange(DLX, true, false);
        }

        @Bean
        Binding dueBinding() {
            return BindingBuilder.bind(dueQueue()).to(dlx()).with("due");
        }
    }
}
