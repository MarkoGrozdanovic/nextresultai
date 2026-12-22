package com.nextresultai.livegateway.config;

import com.nextresultai.livegateway.application.BroadcastMatchEvent;
import com.nextresultai.livegateway.application.port.LiveUpdatePublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Creates the application objects, which do not know Spring. */
@Configuration(proxyBeanMethods = false)
class LiveGatewayConfiguration {

    @Bean
    BroadcastMatchEvent broadcastMatchEvent(LiveUpdatePublisher publisher) {
        return new BroadcastMatchEvent(publisher);
    }
}
