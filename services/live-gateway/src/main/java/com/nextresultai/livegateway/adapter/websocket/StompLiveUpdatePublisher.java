package com.nextresultai.livegateway.adapter.websocket;

import com.nextresultai.events.CommentEvent;
import com.nextresultai.events.EventJson;
import com.nextresultai.events.PredictionEvent;
import com.nextresultai.livegateway.application.LiveMatchUpdate;
import com.nextresultai.livegateway.application.port.LiveUpdatePublisher;
import java.nio.charset.StandardCharsets;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageHeaders;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;
import org.springframework.util.MimeTypeUtils;

/**
 * Sends each update to the subscribers of all live matches and to those of the single match.
 * Predictions have their own destinations, so a client can follow the scores without them. Comments
 * go only to the subscribers of their match, because a page shows those of one match.
 */
@Component
class StompLiveUpdatePublisher implements LiveUpdatePublisher {

    private static final String MATCHES = "/topic/matches/";
    // Cannot be mistaken for a match: a match id always contains a colon.
    private static final String ALL_LIVE_MATCHES = MATCHES + "live";
    private static final String PREDICTIONS = "/topic/predictions/";
    private static final String ALL_LIVE_PREDICTIONS = PREDICTIONS + "live";
    private static final String COMMENTS = "/topic/comments/";

    private final SimpMessagingTemplate messaging;

    StompLiveUpdatePublisher(SimpMessagingTemplate messaging) {
        this.messaging = messaging;
    }

    @Override
    public void publish(LiveMatchUpdate update) {
        messaging.convertAndSend(ALL_LIVE_MATCHES, update);
        messaging.convertAndSend(MATCHES + update.matchId(), update);
    }

    @Override
    public void publish(PredictionEvent event) {
        Message<byte[]> message = jsonMessage(EventJson.predictionToJson(event));
        messaging.send(ALL_LIVE_PREDICTIONS, message);
        messaging.send(PREDICTIONS + event.matchId(), message);
    }

    @Override
    public void publish(CommentEvent event) {
        messaging.send(COMMENTS + event.matchId(), jsonMessage(EventJson.commentToJson(event)));
    }

    /** For JSON of EventJson. The template would write it again, in the format of its own mapper. */
    private static Message<byte[]> jsonMessage(String json) {
        return MessageBuilder.withPayload(json.getBytes(StandardCharsets.UTF_8))
                .setHeader(MessageHeaders.CONTENT_TYPE, MimeTypeUtils.APPLICATION_JSON)
                .build();
    }
}
