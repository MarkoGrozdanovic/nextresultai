package com.nextresultai.ingestion.application.port;

import com.nextresultai.events.MatchEvent;
import java.util.List;

/** Sends match events to the other services. */
public interface MatchEventPublisher {

    /**
     * Publishes the events in order and returns when all of them are stored safely.
     *
     * @throws EventPublishingException if at least one event could not be published
     */
    void publish(List<MatchEvent> events);
}
