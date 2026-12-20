package com.nextresultai.ingestion.application;

import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.ingestion.application.port.MatchEventPublisher;
import com.nextresultai.ingestion.application.port.MatchStateStore;
import com.nextresultai.ingestion.application.port.SportsDataProvider;
import com.nextresultai.ingestion.domain.MatchChangeDetector;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Use case: fetch the live matches and publish what changed since the last poll.
 *
 * <p>The new state is saved only after its events are published. If publishing fails, the next
 * poll finds the same change again, so events can be repeated but are not lost.
 */
public class PollLiveMatches {

    private static final Logger log = LoggerFactory.getLogger(PollLiveMatches.class);

    private final SportsDataProvider provider;
    private final MatchStateStore store;
    private final MatchEventPublisher publisher;
    private final MatchChangeDetector detector;
    private final Clock clock;

    public PollLiveMatches(SportsDataProvider provider, MatchStateStore store,
            MatchEventPublisher publisher, MatchChangeDetector detector, Clock clock) {
        this.provider = provider;
        this.store = store;
        this.publisher = publisher;
        this.detector = detector;
        this.clock = clock;
    }

    /** Runs one poll. A problem with one match does not affect the others. */
    public void run() {
        List<MatchSnapshot> liveMatches = provider.fetchLiveMatches();
        Set<String> noLongerListed = new HashSet<>(store.findLiveMatchIds());

        for (MatchSnapshot match : liveMatches) {
            noLongerListed.remove(match.matchId());
            isolateFailure(match.matchId(), () -> update(match));
        }
        for (String matchId : noLongerListed) {
            isolateFailure(matchId, () -> updateUnlisted(matchId));
        }
    }

    private void update(MatchSnapshot current) {
        String matchId = current.matchId();
        boolean inPlay = current.status().isInPlay();
        // Added first: if the service stops half-way, the end of the match is still noticed.
        if (inPlay) {
            store.addLiveMatch(matchId);
        }
        MatchSnapshot previous = store.findSnapshot(matchId).orElse(null);
        List<MatchEvent> events = detector.detect(previous, current, clock.instant());
        if (!events.isEmpty()) {
            publisher.publish(events);
        }
        store.saveSnapshot(current);
        if (!inPlay) {
            store.removeLiveMatch(matchId);
        }
    }

    /** Handles a match that was live before, but is missing from the live list now. */
    private void updateUnlisted(String matchId) {
        Optional<MatchSnapshot> current = provider.fetchMatch(matchId);
        if (current.isPresent()) {
            update(current.get());
        } else if (store.findSnapshot(matchId).isPresent()) {
            log.warn("Provider does not know live match {}, trying again at the next poll", matchId);
        } else {
            log.warn("Giving up on match {}: unknown to the provider, stored state expired",
                    matchId);
            store.removeLiveMatch(matchId);
        }
    }

    private static void isolateFailure(String matchId, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            log.error("Could not update match {}, trying again at the next poll", matchId, e);
        }
    }
}
