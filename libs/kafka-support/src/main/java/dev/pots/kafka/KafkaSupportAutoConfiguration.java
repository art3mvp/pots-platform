package dev.pots.kafka;

import dev.pots.events.Topics;
import org.apache.kafka.common.TopicPartition;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.backoff.ExponentialBackOff;
import tools.jackson.databind.json.JsonMapper;

/**
 * Wires the shared Kafka plumbing into any service that has this library on its classpath.
 *
 * <p>The outbox and the duplicate detection are stored in the service's SQL database, so they
 * are only created for services that have one. A service without it (the portfolio read model
 * keeps its data in DynamoDB) still gets the event reader and the retry and dead-letter
 * handling.
 */
@AutoConfiguration(afterName = "org.springframework.boot.jdbc.autoconfigure.JdbcClientAutoConfiguration")
@EnableScheduling
public class KafkaSupportAutoConfiguration {

    /** Creates the auto-configuration. */
    public KafkaSupportAutoConfiguration() {
    }

    /**
     * Writer used by services to store events in their outbox.
     *
     * @param jdbc database access
     * @param json JSON mapper
     * @return the writer
     */
    @Bean
    @ConditionalOnBean(JdbcClient.class)
    OutboxWriter outboxWriter(JdbcClient jdbc, JsonMapper json) {
        return new OutboxWriter(jdbc, json);
    }

    /**
     * Relay that publishes the outbox. Can be switched off with
     * {@code pots.outbox.relay-enabled=false}, which tests use to control timing.
     *
     * @param jdbc database access
     * @param kafka Kafka producer
     * @param transactionManager transaction manager of the service database
     * @return the relay
     */
    @Bean
    @ConditionalOnBean(JdbcClient.class)
    @ConditionalOnProperty(name = "pots.outbox.relay-enabled", havingValue = "true", matchIfMissing = true)
    OutboxRelay outboxRelay(
            JdbcClient jdbc, KafkaOperations<String, String> kafka, PlatformTransactionManager transactionManager) {
        return new OutboxRelay(jdbc, kafka, new TransactionTemplate(transactionManager));
    }

    /**
     * Duplicate detection for consumers.
     *
     * @param jdbc database access
     * @return the helper
     */
    @Bean
    @ConditionalOnBean(JdbcClient.class)
    ProcessedEvents processedEvents(JdbcClient jdbc) {
        return new ProcessedEvents(jdbc);
    }

    /**
     * Reader for event headers and payloads.
     *
     * @param json JSON mapper
     * @return the reader
     */
    @Bean
    EventReader eventReader(JsonMapper json) {
        return new EventReader(json);
    }

    /**
     * What a listener does when handling a message throws.
     *
     * <p>The message is retried in place up to three more times with a growing pause (0.5 s,
     * 1 s, 2 s). Retrying in place keeps the partition blocked, which is deliberate: events of
     * one account must be applied in order, so a later event must not overtake a failing one.
     * After the last attempt the message goes to the topic's dead-letter topic and the
     * consumer moves on. Messages that can never succeed skip the retries. See ADR-0007.
     *
     * @param kafka producer used to publish to the dead-letter topic
     * @return the error handler picked up by Spring Kafka listeners
     */
    @Bean
    CommonErrorHandler kafkaErrorHandler(KafkaOperations<String, String> kafka) {
        DeadLetterPublishingRecoverer toDeadLetterTopic = new DeadLetterPublishingRecoverer(
                kafka, (record, exception) -> new TopicPartition(Topics.dlq(record.topic()), -1));
        ExponentialBackOff backOff = new ExponentialBackOff(500, 2.0);
        backOff.setMaxAttempts(3);
        DefaultErrorHandler handler = new DefaultErrorHandler(toDeadLetterTopic, backOff);
        handler.addNotRetryableExceptions(MalformedEventException.class);
        return handler;
    }
}
