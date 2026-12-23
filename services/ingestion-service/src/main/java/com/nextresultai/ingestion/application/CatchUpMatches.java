package com.nextresultai.ingestion.application;

import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.events.MatchStatus;
import com.nextresultai.ingestion.application.port.MatchEventPublisher;
import com.nextresultai.ingestion.application.port.MatchStateStore;
import com.nextresultai.ingestion.application.port.SportsDataProvider;
import com.nextresultai.ingestion.domain.MatchChangeDetector;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Use case: publish what happened to recent matches while this service was not running.
 *
 * <p>Compares recent matches with their stored state. Matches in play are skipped, because
 * {@link PollLiveMatches} finds them within seconds.
 *
 * <p>A run continues where the last one ended, so an outage of any length leaves no gap. It goes
 * forward in steps. The states of a step are saved only after its events are published, and then
 * the end of the step is remembered. A failed step is repeated by the next run, and a run after a
 * successful one finds nothing to publish.
 */
public class CatchUpMatches {

    private static final Logger log = LoggerFactory.getLogger(CatchUpMatches.class);

    /** Limits how many events are published together after a long outage. */
    private static final Duration STEP = Duration.ofHours(12);

    private final SportsDataProvider provider;
    private final MatchStateStore store;
    private final MatchEventPublisher publisher;
    private final MatchChangeDetector detector;
    private final Clock clock;
    private final Duration window;

    /**
     * @param window how long before the end of the last catch-up a match may have kicked off, or
     *               before now if there was none. It must be longer than any match, because matches
     *               that were in play at the last catch-up were skipped.
     */
    public CatchUpMatches(SportsDataProvider provider, MatchStateStore store,
            MatchEventPublisher publisher, MatchChangeDetector detector, Clock clock,
            Duration window) {
        this.provider = provider;
        this.store = store;
        this.publisher = publisher;
        this.detector = detector;
        this.clock = clock;
        this.window = window;
    }

    public void run() {
        Instant now = clock.instant();
        Instant from = store.findCaughtUpUntil()
                .filter(caughtUpUntil -> caughtUpUntil.isBefore(now))
                .orElse(now)
                .minus(window);
        while (from.isBefore(now)) {
            Instant stepEnd = from.plus(STEP);
            Instant to = stepEnd.isBefore(now) ? stepEnd : now;
            catchUp(from, to, now);
            store.saveCaughtUpUntil(to);
            from = to;
        }
    }

    private void catchUp(Instant from, Instant to, Instant now) {
        List<MatchSnapshot> checked = new ArrayList<>();
        List<MatchEvent> events = new ArrayList<>();
        for (MatchSnapshot match : provider.fetchMatches(from, to)) {
            MatchSnapshot previous = store.findSnapshot(match.matchId()).orElse(null);
            if (match.status().isInPlay() || isOutdated(previous, match)) {
                continue;
            }
            checked.add(match);
            events.addAll(detector.detect(previous, match, now));
        }
        // All at once: with one call per match, a broken Kafka would block the live poll for hours.
        if (!events.isEmpty()) {
            publisher.publish(events);
        }
        // Unchanged matches are saved too, so that they do not expire inside a long window.
        checked.forEach(store::saveSnapshot);
        log.info("Checked {} matches from {} to {}, published {} events",
                checked.size(), from, to, events.size());
    }

    /** The match list of a provider can be behind its live list. Never undo a start. */
    private static boolean isOutdated(MatchSnapshot previous, MatchSnapshot current) {
        return previous != null && SyncFixtures.hasStarted(previous)
                && current.status() == MatchStatus.SCHEDULED;
    }
}
