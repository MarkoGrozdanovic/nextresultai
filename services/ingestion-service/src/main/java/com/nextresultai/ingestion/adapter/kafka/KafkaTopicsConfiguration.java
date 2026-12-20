package com.nextresultai.ingestion.adapter.kafka;

import com.nextresultai.events.Topics;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/** Topics that are created at startup, because the broker does not create them automatically. */
@Configuration(proxyBeanMethods = false)
class KafkaTopicsConfiguration {

    @Bean
    NewTopic matchEventsTopic() {
        return TopicBuilder.name(Topics.MATCH_EVENTS).partitions(6).replicas(1).build();
    }

    @Bean
    NewTopic fixtureEventsTopic() {
        return TopicBuilder.name(Topics.FIXTURE_EVENTS).partitions(3).replicas(1).build();
    }
}
