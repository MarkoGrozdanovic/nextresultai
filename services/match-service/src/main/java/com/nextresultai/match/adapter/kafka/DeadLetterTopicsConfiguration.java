package com.nextresultai.match.adapter.kafka;

import com.nextresultai.events.Topics;
import java.time.Duration;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/** Dead-letter topics, created at startup. The ingestion service creates the event topics. */
@Configuration(proxyBeanMethods = false)
class DeadLetterTopicsConfiguration {

    /** Longer than the Kafka default of 7 days, so there is time to find and fix the cause. */
    private static final Duration RETENTION = Duration.ofDays(30);

    @Bean
    NewTopic matchEventsDeadLetterTopic() {
        return deadLetterTopic(Topics.MATCH_EVENTS);
    }

    @Bean
    NewTopic fixtureEventsDeadLetterTopic() {
        return deadLetterTopic(Topics.FIXTURE_EVENTS);
    }

    private static NewTopic deadLetterTopic(String topic) {
        return TopicBuilder.name(Topics.deadLetter(topic)).partitions(3).replicas(1)
                .config(TopicConfig.RETENTION_MS_CONFIG, Long.toString(RETENTION.toMillis()))
                .build();
    }
}
