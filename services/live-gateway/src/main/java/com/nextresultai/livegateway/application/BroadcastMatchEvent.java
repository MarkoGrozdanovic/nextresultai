package com.nextresultai.livegateway.application;

import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.livegateway.application.port.LiveUpdatePublisher;

/** Use case: tell the connected browsers about a match event. */
public class BroadcastMatchEvent {

    private final LiveUpdatePublisher publisher;

    public BroadcastMatchEvent(LiveUpdatePublisher publisher) {
        this.publisher = publisher;
    }

    public void broadcast(MatchEvent event) {
        publisher.publish(toUpdate(event));
    }

    private static LiveMatchUpdate toUpdate(MatchEvent event) {
        MatchSnapshot match = event.match();
        return new LiveMatchUpdate(
                match.matchId(),
                event.type(),
                match.sport(),
                match.league().name(),
                match.home().name(),
                match.away().name(),
                match.homeScore(),
                match.awayScore(),
                match.status(),
                match.clock(),
                event.occurredAt());
    }
}
