package com.nextresultai.ingestion.adapter.simulator;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of the match simulator.
 *
 * @param seed            start value of the random numbers; another seed gives other matches
 * @param speed           how many times faster than real time the matches are played
 * @param kickoffInterval real time between two kickoffs, in whole seconds
 * @param fixtureHorizon  how long before kickoff a match is announced
 */
@ConfigurationProperties("nextresultai.simulator")
record SimulatorProperties(
        long seed, int speed, Duration kickoffInterval, Duration fixtureHorizon) {

    SimulatorProperties {
        if (speed < 1) {
            throw new IllegalArgumentException("speed must be at least 1, but was " + speed);
        }
        if (kickoffInterval == null || kickoffInterval.toSeconds() < 1) {
            throw new IllegalArgumentException("kickoff-interval must be at least 1s");
        }
        if (fixtureHorizon == null || fixtureHorizon.isNegative()) {
            throw new IllegalArgumentException("fixture-horizon is required, not negative");
        }
    }
}
