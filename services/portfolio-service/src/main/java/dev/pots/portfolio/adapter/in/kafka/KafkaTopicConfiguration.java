package dev.pots.portfolio.adapter.in.kafka;

import dev.pots.events.Topics;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Declares the topics this service reads and its dead-letter topics. Spring creates missing
 * topics at startup, so the service can start before the services that publish to them.
 */
@Configuration
class KafkaTopicConfiguration {

    @Bean
    NewTopic moneyEvents() {
        return TopicBuilder.name(Topics.MONEY_EVENTS).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic dealingEvents() {
        return TopicBuilder.name(Topics.DEALING_EVENTS).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic moneyEventsDlq() {
        return TopicBuilder.name(Topics.dlq(Topics.MONEY_EVENTS)).partitions(1).replicas(1).build();
    }

    @Bean
    NewTopic dealingEventsDlq() {
        return TopicBuilder.name(Topics.dlq(Topics.DEALING_EVENTS)).partitions(1).replicas(1).build();
    }
}
