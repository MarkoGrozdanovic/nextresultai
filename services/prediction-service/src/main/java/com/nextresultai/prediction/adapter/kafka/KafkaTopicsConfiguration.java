package com.nextresultai.prediction.adapter.kafka;

import com.nextresultai.events.Topics;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/** The topic that this service publishes to. */
@Configuration(proxyBeanMethods = false)
class KafkaTopicsConfiguration {

    @Bean
    NewTopic predictionEventsTopic() {
        return TopicBuilder.name(Topics.PREDICTION_EVENTS).partitions(6).replicas(1).build();
    }
}
