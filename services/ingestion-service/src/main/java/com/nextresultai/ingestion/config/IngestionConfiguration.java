package com.nextresultai.ingestion.config;

import com.nextresultai.ingestion.application.CatchUpMatches;
import com.nextresultai.ingestion.application.PollLiveMatches;
import com.nextresultai.ingestion.application.SyncFixtures;
import com.nextresultai.ingestion.application.port.MatchEventPublisher;
import com.nextresultai.ingestion.application.port.MatchStateStore;
import com.nextresultai.ingestion.application.port.SportsDataProvider;
import com.nextresultai.ingestion.domain.MatchChangeDetector;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Creates the domain and application objects, which do not know Spring. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(IngestionProperties.class)
class IngestionConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    MatchChangeDetector matchChangeDetector() {
        return new MatchChangeDetector();
    }

    @Bean
    PollLiveMatches pollLiveMatches(SportsDataProvider provider, MatchStateStore store,
            MatchEventPublisher publisher, MatchChangeDetector detector, Clock clock) {
        return new PollLiveMatches(provider, store, publisher, detector, clock);
    }

    @Bean
    SyncFixtures syncFixtures(SportsDataProvider provider, MatchStateStore store,
            MatchEventPublisher publisher, MatchChangeDetector detector, Clock clock,
            IngestionProperties properties) {
        return new SyncFixtures(provider, store, publisher, detector, clock,
                properties.fixtureSync().daysAhead());
    }

    @Bean
    CatchUpMatches catchUpMatches(SportsDataProvider provider, MatchStateStore store,
            MatchEventPublisher publisher, MatchChangeDetector detector, Clock clock,
            IngestionProperties properties) {
        return new CatchUpMatches(provider, store, publisher, detector, clock,
                properties.catchUp().window());
    }
}
