package dev.pots.ledger.adapter.out.messaging;

import dev.pots.events.Topics;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Declares the topics this service owns or needs. Spring creates missing topics at startup;
 * the brokers have automatic topic creation switched off so that a typo cannot create one.
 */
@Configuration
class KafkaTopicConfiguration {

    @Bean
    NewTopic moneyEvents() {
        return TopicBuilder.name(Topics.MONEY_EVENTS).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic accountEvents() {
        return TopicBuilder.name(Topics.ACCOUNT_EVENTS).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic accountEventsDlq() {
        return TopicBuilder.name(Topics.dlq(Topics.ACCOUNT_EVENTS)).partitions(1).replicas(1).build();
    }
}
