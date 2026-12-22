package com.nextresultai.livegateway.adapter.websocket;

import com.nextresultai.livegateway.application.LiveMatchUpdate;
import com.nextresultai.livegateway.application.port.LiveUpdatePublisher;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

/** Sends each update to the subscribers of all live matches and to those of the single match. */
@Component
class StompLiveUpdatePublisher implements LiveUpdatePublisher {

    private static final String MATCHES = "/topic/matches/";
    // Cannot be mistaken for a match: a match id always contains a colon.
    private static final String ALL_LIVE_MATCHES = MATCHES + "live";

    private final SimpMessagingTemplate messaging;

    StompLiveUpdatePublisher(SimpMessagingTemplate messaging) {
        this.messaging = messaging;
    }

    @Override
    public void publish(LiveMatchUpdate update) {
        messaging.convertAndSend(ALL_LIVE_MATCHES, update);
        messaging.convertAndSend(MATCHES + update.matchId(), update);
    }
}
