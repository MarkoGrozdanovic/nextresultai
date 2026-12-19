package com.nextresultai.ingestion.adapter.kafka;

import com.nextresultai.events.EventJson;
import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.MatchEventType;
import com.nextresultai.events.Topics;
import com.nextresultai.ingestion.application.port.EventPublishingException;
import com.nextresultai.ingestion.application.port.MatchEventPublisher;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/** Sends events to Kafka as JSON, with the match id as the key. */
@Component
class KafkaMatchEventPublisher implements MatchEventPublisher {

    private final KafkaTemplate<String, String> kafka;

    KafkaMatchEventPublisher(KafkaTemplate<String, String> kafka) {
        this.kafka = kafka;
    }

    @Override
    public void publish(List<MatchEvent> events) {
        try {
            CompletableFuture<?>[] results = events.stream()
                    .map(event -> kafka.send(topicOf(event.type()), event.match().matchId(),
                            EventJson.toJson(event)))
                    .toArray(CompletableFuture[]::new);
            // Ends at the latest after the delivery timeout of the producer.
            CompletableFuture.allOf(results).join();
        } catch (CompletionException | KafkaException e) {
            throw new EventPublishingException(
                    "Could not publish " + events.size() + " events", e);
        }
    }

    static String topicOf(MatchEventType type) {
        return switch (type) {
            case MATCH_SCHEDULED, MATCH_RESCHEDULED, MATCH_CANCELLED -> Topics.FIXTURE_EVENTS;
            case MATCH_STARTED, SCORE_CHANGED, STATUS_CHANGED, CLOCK_UPDATED, MATCH_FINISHED ->
                    Topics.MATCH_EVENTS;
        };
    }
}
