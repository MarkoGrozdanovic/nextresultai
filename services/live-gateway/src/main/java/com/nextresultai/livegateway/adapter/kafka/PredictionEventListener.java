package com.nextresultai.livegateway.adapter.kafka;

import com.nextresultai.events.EventJson;
import com.nextresultai.events.Topics;
import com.nextresultai.livegateway.application.port.LiveUpdatePublisher;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Receives the changed live predictions and forwards them. A message that fails is logged and
 * skipped, for the same reasons as in {@link MatchEventListener}.
 */
@Component
class PredictionEventListener {

    private static final Logger log = LoggerFactory.getLogger(PredictionEventListener.class);

    private final LiveUpdatePublisher publisher;

    PredictionEventListener(LiveUpdatePublisher publisher) {
        this.publisher = publisher;
    }

    @KafkaListener(topics = Topics.PREDICTION_EVENTS)
    void onMessage(ConsumerRecord<String, String> message) {
        try {
            publisher.publish(EventJson.predictionFromJson(message.value()));
        } catch (RuntimeException e) {
            // Nothing may escape: Spring Kafka would deliver the message again.
            log.warn("Skipped message {}-{}@{} with key {}", message.topic(),
                    message.partition(), message.offset(), message.key(), e);
        }
    }
}
