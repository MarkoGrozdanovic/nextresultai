package com.nextresultai.prediction.adapter.kafka;

import com.nextresultai.events.EventJson;
import com.nextresultai.events.Topics;
import com.nextresultai.prediction.application.ProcessMatchEvent;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Receives the events of both topics, one transaction per event.
 *
 * <p>The transaction ends when this method returns. Only then does the container commit the
 * offset, so an event whose transaction fails is delivered again.
 */
@Component
class MatchEventListener {

    private final ProcessMatchEvent processMatchEvent;

    MatchEventListener(ProcessMatchEvent processMatchEvent) {
        this.processMatchEvent = processMatchEvent;
    }

    @KafkaListener(topics = {Topics.MATCH_EVENTS, Topics.FIXTURE_EVENTS})
    @Transactional
    public void onEvent(String json) {
        processMatchEvent.apply(EventJson.fromJson(json));
    }
}
