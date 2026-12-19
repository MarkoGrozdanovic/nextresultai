package com.nextresultai.match.config;

import com.nextresultai.match.application.ApplyMatchEvent;
import com.nextresultai.match.application.port.MatchRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Creates the application objects, which do not know Spring. */
@Configuration(proxyBeanMethods = false)
class MatchConfiguration {

    @Bean
    ApplyMatchEvent applyMatchEvent(MatchRepository matches) {
        return new ApplyMatchEvent(matches);
    }
}
