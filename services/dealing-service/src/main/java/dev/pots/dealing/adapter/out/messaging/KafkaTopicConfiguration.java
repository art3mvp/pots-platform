package dev.pots.dealing.adapter.out.messaging;

import dev.pots.events.Topics;
import java.time.Clock;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Declares the topic this service owns. Spring creates a missing topic at startup; the brokers
 * have automatic topic creation switched off so that a typo cannot create one.
 */
@Configuration
class KafkaTopicConfiguration {

    @Bean
    NewTopic dealingEvents() {
        return TopicBuilder.name(Topics.DEALING_EVENTS).partitions(3).replicas(1).build();
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
