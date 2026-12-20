package com.nextresultai.ingestion.adapter.simulator;

import com.nextresultai.ingestion.application.port.SportsDataProvider;
import java.time.Clock;
import java.util.SplittableRandom;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
        name = "nextresultai.provider", havingValue = "simulator", matchIfMissing = true)
@EnableConfigurationProperties(SimulatorProperties.class)
class SimulatorConfiguration {

    /** Makes the numbers of one seed differ from those of the next one. */
    private static final long SEED_FACTOR = 1_000_000_007L;

    @Bean
    SportsDataProvider simulatedSportsDataProvider(SimulatorProperties properties, Clock clock) {
        // Not java.util.Random: its first numbers are similar for seeds that are close together.
        return new SimulatedSportsDataProvider(properties, clock, kickoffSecond ->
                new SplittableRandom(properties.seed() * SEED_FACTOR + kickoffSecond));
    }
}
