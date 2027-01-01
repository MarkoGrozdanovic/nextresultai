package com.nextresultai.livegateway.application.port;

import com.nextresultai.events.CommentEvent;
import com.nextresultai.events.PredictionEvent;
import com.nextresultai.livegateway.application.LiveMatchUpdate;

/** Sends live updates to the browsers connected to this instance. */
public interface LiveUpdatePublisher {

    void publish(LiveMatchUpdate update);

    /** Sends the event unchanged, because it already carries only what a browser shows. */
    void publish(PredictionEvent event);

    /** Sends the event unchanged too. It never has the text of a deleted comment. */
    void publish(CommentEvent event);
}
