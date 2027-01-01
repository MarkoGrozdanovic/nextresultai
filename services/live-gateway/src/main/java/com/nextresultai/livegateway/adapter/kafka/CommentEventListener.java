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
 * Receives the new and deleted comments and forwards them. A message that fails is logged and
 * skipped, as in {@link MatchEventListener}. A browser loads the comments again after a reconnect.
 */
@Component
class CommentEventListener {

    private static final Logger log = LoggerFactory.getLogger(CommentEventListener.class);

    private final LiveUpdatePublisher publisher;

    CommentEventListener(LiveUpdatePublisher publisher) {
        this.publisher = publisher;
    }

    @KafkaListener(topics = Topics.COMMENT_EVENTS)
    void onMessage(ConsumerRecord<String, String> message) {
        try {
            publisher.publish(EventJson.commentFromJson(message.value()));
        } catch (RuntimeException e) {
            // Nothing may escape: Spring Kafka would deliver the message again.
            log.warn("Skipped message {}-{}@{} with key {}", message.topic(),
                    message.partition(), message.offset(), message.key(), e);
        }
    }
}
