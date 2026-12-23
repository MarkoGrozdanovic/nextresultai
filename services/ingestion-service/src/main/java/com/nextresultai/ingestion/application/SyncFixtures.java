package com.nextresultai.ingestion.application;

import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.events.MatchStatus;
import com.nextresultai.ingestion.application.port.MatchEventPublisher;
import com.nextresultai.ingestion.application.port.MatchStateStore;
import com.nextresultai.ingestion.application.port.SportsDataProvider;
import com.nextresultai.ingestion.domain.MatchChangeDetector;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Use case: fetch the upcoming matches and publish changes to the fixture list.
 *
 * <p>Matches that have started belong to {@link PollLiveMatches} and {@link CatchUpMatches} and are
 * skipped here.
 */
public class SyncFixtures {

    private static final Logger log = LoggerFactory.getLogger(SyncFixtures.class);

    private final SportsDataProvider provider;
    private final MatchStateStore store;
    private final MatchEventPublisher publisher;
    private final MatchChangeDetector detector;
    private final Clock clock;
    private final int daysAhead;

    public SyncFixtures(SportsDataProvider provider, MatchStateStore store,
            MatchEventPublisher publisher, MatchChangeDetector detector, Clock clock,
            int daysAhead) {
        this.provider = provider;
        this.store = store;
        this.publisher = publisher;
        this.detector = detector;
        this.clock = clock;
        this.daysAhead = daysAhead;
    }

    /** Syncs today and the configured number of days after it. A failed day is skipped. */
    public void run() {
        LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
        for (int day = 0; day <= daysAhead; day++) {
            LocalDate date = today.plusDays(day);
            try {
                sync(date);
            } catch (RuntimeException e) {
                log.error("Could not sync the fixtures of {}", date, e);
            }
        }
    }

    private void sync(LocalDate date) {
        Instant now = clock.instant();
        List<MatchSnapshot> upcoming = new ArrayList<>();
        List<MatchEvent> events = new ArrayList<>();
        for (MatchSnapshot fixture : provider.fetchFixtures(date)) {
            MatchSnapshot previous = store.findSnapshot(fixture.matchId()).orElse(null);
            if (hasStarted(fixture) || (previous != null && hasStarted(previous))) {
                continue;
            }
            upcoming.add(fixture);
            events.addAll(detector.detect(previous, fixture, now));
        }
        if (!events.isEmpty()) {
            publisher.publish(events);
        }
        // Unchanged fixtures are saved too, so that they do not expire before the match.
        upcoming.forEach(store::saveSnapshot);
        log.info("Synced {} fixtures of {}, published {} events",
                upcoming.size(), date, events.size());
    }

    static boolean hasStarted(MatchSnapshot match) {
        return match.status().isInPlay() || match.status() == MatchStatus.FINISHED;
    }
}
