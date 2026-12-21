package com.nextresultai.livegateway.adapter.websocket;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of the live gateway.
 *
 * @param allowedOrigins websites that may open a WebSocket connection, at least one
 */
@ConfigurationProperties("nextresultai.live-gateway")
record LiveGatewayProperties(List<String> allowedOrigins) {

    LiveGatewayProperties {
        if (allowedOrigins == null || allowedOrigins.isEmpty()) {
            throw new IllegalArgumentException("allowed-origins needs at least one origin");
        }
        allowedOrigins = List.copyOf(allowedOrigins);
    }
}
