package com.nextresultai.match.adapter.kafka;

import com.nextresultai.events.EventJson;
import com.nextresultai.events.Topics;
import com.nextresultai.match.application.ApplyMatchEvent;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Receives the events of both topics and stores them, one transaction per event.
 *
 * <p>The transaction ends when this method returns. Only then does the container commit the
 * offset, so an event whose transaction fails is delivered again.
 */
@Component
class MatchEventListener {

    private final ApplyMatchEvent applyMatchEvent;

    MatchEventListener(ApplyMatchEvent applyMatchEvent) {
        this.applyMatchEvent = applyMatchEvent;
    }

    @KafkaListener(topics = {Topics.MATCH_EVENTS, Topics.FIXTURE_EVENTS})
    @Transactional
    public void onEvent(String json) {
        applyMatchEvent.apply(EventJson.fromJson(json));
    }
}
