package com.nextresultai.livegateway.application.port;

import com.nextresultai.livegateway.application.LiveMatchUpdate;

/** Sends live updates to the browsers connected to this instance. */
public interface LiveUpdatePublisher {

    void publish(LiveMatchUpdate update);
}
