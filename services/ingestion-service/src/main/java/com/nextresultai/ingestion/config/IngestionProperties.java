package com.nextresultai.ingestion.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of the regular jobs.
 *
 * @param schedulingEnabled whether the jobs run at all; tests turn them off
 * @param livePoll          settings of the live poll
 * @param fixtureSync       settings of the fixture sync
 * @param catchUp           settings of the catch-up of missed matches
 */
@ConfigurationProperties("nextresultai.ingestion")
public record IngestionProperties(
        boolean schedulingEnabled, LivePoll livePoll, FixtureSync fixtureSync,
        CatchUp catchUp) {

    /**
     * @param interval pause between the end of a poll and the start of the next one
     */
    public record LivePoll(Duration interval) {

        public LivePoll {
            if (interval == null || !interval.isPositive()) {
                throw new IllegalArgumentException("live-poll.interval must be positive");
            }
        }
    }

    /**
     * @param daysAhead number of days to sync after today
     * @param cron      when to sync, in UTC, in addition to the sync at startup
     */
    public record FixtureSync(int daysAhead, String cron) {

        public FixtureSync {
            if (daysAhead < 0) {
                throw new IllegalArgumentException("fixture-sync.days-ahead must not be negative");
            }
        }
    }

    /**
     * @param window   how far before the end of the last catch-up to look for missed changes, by
     *                 kickoff time; before now if there was no catch-up yet
     * @param interval pause between the end of a catch-up and the start of the next one; the first
     *                 one runs at startup
     */
    public record CatchUp(Duration window, Duration interval) {

        public CatchUp {
            if (window == null || !window.isPositive()) {
                throw new IllegalArgumentException("catch-up.window must be positive");
            }
            if (interval == null || !interval.isPositive()) {
                throw new IllegalArgumentException("catch-up.interval must be positive");
            }
        }
    }
}
