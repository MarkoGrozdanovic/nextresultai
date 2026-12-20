package com.nextresultai.ingestion.application;

import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.MatchEventType;
import com.nextresultai.ingestion.application.port.EventPublishingException;
import com.nextresultai.ingestion.application.port.MatchEventPublisher;
import java.util.ArrayList;
import java.util.List;

/** Remembers the published events. Fails for the match set in {@code failFor}. */
class RecordingPublisher implements MatchEventPublisher {

    final List<MatchEvent> events = new ArrayList<>();
    String failFor;

    @Override
    public void publish(List<MatchEvent> newEvents) {
        if (newEvents.stream().anyMatch(event -> event.match().matchId().equals(failFor))) {
            throw new EventPublishingException("Kafka is down", null);
        }
        events.addAll(newEvents);
    }

    List<MatchEventType> types() {
        return events.stream().map(MatchEvent::type).toList();
    }
}
