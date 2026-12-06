package com.quizverse.chassis;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quizverse.chassis.events.DomainEventPublisher;
import com.quizverse.chassis.events.EventFactory;
import com.quizverse.chassis.outbox.IdempotentConsumer;
import com.quizverse.chassis.outbox.JdbcOutboxPublisher;
import com.quizverse.chassis.outbox.OutboxRelay;
import com.quizverse.chassis.web.GlobalExceptionHandler;
import io.micrometer.tracing.Tracer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.backoff.FixedBackOff;

import javax.sql.DataSource;

/**
 * Microservice chassis (Microservices Patterns 11.4): cross-cutting concerns every service gets for free —
 * event envelope, transactional outbox, idempotent consumers, Kafka error handling with dead-letter topics,
 * RFC 7807 errors, security, metrics, tracing and structured logs (see quiz-chassis-defaults.yml).
 */
@AutoConfiguration(after = {KafkaAutoConfiguration.class, DataSourceAutoConfiguration.class,
        JdbcTemplateAutoConfiguration.class, HibernateJpaAutoConfiguration.class, TransactionAutoConfiguration.class})
@EnableScheduling
@Import({GlobalExceptionHandler.class, com.quizverse.chassis.web.OpenApiConfig.class})
public class ChassisAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public EventFactory eventFactory(ObjectMapper mapper, @Value("${spring.application.name}") String app,
                                     ObjectProvider<Tracer> tracer) {
        return new EventFactory(mapper, app, tracer);
    }

    /** Failed records are retried 3 times, then sent to "<topic>.DLT" for inspection. */
    @Bean
    @ConditionalOnMissingBean(CommonErrorHandler.class)
    public DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<?, ?> template) {
        DefaultErrorHandler handler = new DefaultErrorHandler(new DeadLetterPublishingRecoverer(template), new FixedBackOff(1000L, 3));
        handler.addNotRetryableExceptions(IllegalArgumentException.class);
        return handler;
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(JdbcTemplate.class)
    @ConditionalOnBean(DataSource.class)
    static class OutboxConfiguration {

        @Bean
        @ConditionalOnMissingBean(DomainEventPublisher.class)
        DomainEventPublisher domainEventPublisher(JdbcTemplate jdbc, EventFactory factory) {
            return new JdbcOutboxPublisher(jdbc, factory);
        }

        @Bean
        IdempotentConsumer idempotentConsumer(JdbcTemplate jdbc) {
            return new IdempotentConsumer(jdbc);
        }

        @Bean
        OutboxRelay outboxRelay(JdbcTemplate jdbc, KafkaTemplate<String, String> kafka, PlatformTransactionManager txm) {
            return new OutboxRelay(jdbc, kafka, new TransactionTemplate(txm));
        }
    }
}
