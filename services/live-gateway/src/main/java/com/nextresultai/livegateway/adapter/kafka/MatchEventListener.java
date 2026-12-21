package com.nextresultai.livegateway.adapter.kafka;

import com.nextresultai.events.EventJson;
import com.nextresultai.events.Topics;
import com.nextresultai.livegateway.application.BroadcastMatchEvent;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Receives the events of matches in progress and broadcasts them.
 *
 * <p>Live push is best effort. A message that fails is logged and skipped, because a retry would
 * delay the updates behind it, and the next event of the match carries the full state again.
 */
@Component
class MatchEventListener {

    private static final Logger log = LoggerFactory.getLogger(MatchEventListener.class);

    private final BroadcastMatchEvent broadcastMatchEvent;

    MatchEventListener(BroadcastMatchEvent broadcastMatchEvent) {
        this.broadcastMatchEvent = broadcastMatchEvent;
    }

    // Takes the whole record, so that a message without a value also gets here and is skipped.
    @KafkaListener(topics = Topics.MATCH_EVENTS)
    void onMessage(ConsumerRecord<String, String> message) {
        try {
            broadcastMatchEvent.broadcast(EventJson.fromJson(message.value()));
        } catch (RuntimeException e) {
            // Nothing may escape: Spring Kafka would deliver the message again.
            log.warn("Skipped message {}-{}@{} with key {}", message.topic(),
                    message.partition(), message.offset(), message.key(), e);
        }
    }
}
