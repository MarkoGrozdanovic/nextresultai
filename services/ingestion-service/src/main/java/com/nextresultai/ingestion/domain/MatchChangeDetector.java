package com.nextresultai.ingestion.domain;

import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.MatchEventType;
import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.events.MatchStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Compares two states of a match and decides which events describe the difference.
 *
 * <p>One comparison can give several events, for example a goal and the end of the match. They are
 * returned in the order in which they happened. Every event carries the complete current state.
 */
public class MatchChangeDetector {

    /**
     * Returns the events to publish, or an empty list if nothing relevant changed.
     *
     * @param previous   last known state, or {@code null} if the match is seen for the first time
     * @param current    state just received from the provider
     * @param occurredAt time to put on the events
     */
    public List<MatchEvent> detect(
            MatchSnapshot previous, MatchSnapshot current, Instant occurredAt) {
        if (previous != null && !previous.matchId().equals(current.matchId())) {
            throw new IllegalArgumentException("Cannot compare different matches: "
                    + previous.matchId() + " and " + current.matchId());
        }
        List<MatchEventType> types = previous == null
                ? List.of(firstSeen(current.status()))
                : changes(previous, current);
        String source = providerOf(current);
        return types.stream()
                .map(type -> MatchEvent.create(type, occurredAt, source, current))
                .toList();
    }

    private static MatchEventType firstSeen(MatchStatus status) {
        return switch (status) {
            case SCHEDULED -> MatchEventType.MATCH_SCHEDULED;
            case POSTPONED -> MatchEventType.MATCH_RESCHEDULED;
            case CANCELLED -> MatchEventType.MATCH_CANCELLED;
            case LIVE, HALFTIME -> MatchEventType.MATCH_STARTED;
            case FINISHED -> MatchEventType.MATCH_FINISHED;
        };
    }

    private static List<MatchEventType> changes(MatchSnapshot previous, MatchSnapshot current) {
        List<MatchEventType> types = new ArrayList<>();
        if (previous.status() != current.status()) {
            if (current.status() == MatchStatus.FINISHED && !hasStarted(previous.status())) {
                // The whole match was missed, so its start was never published.
                types.add(MatchEventType.MATCH_STARTED);
            }
            types.add(statusChange(previous.status(), current.status()));
        } else if (!hasStarted(current.status())
                && !previous.kickoff().equals(current.kickoff())) {
            types.add(MatchEventType.MATCH_RESCHEDULED);
        }
        if (scoreChanged(previous, current)) {
            // A goal comes after the start, but before the halftime or the end it was seen with.
            int position = types.contains(MatchEventType.MATCH_STARTED) ? 1 : 0;
            types.add(position, MatchEventType.SCORE_CHANGED);
        }
        // Any other event already carries the new clock.
        if (types.isEmpty() && current.status().isInPlay()
                && !Objects.equals(previous.clock(), current.clock())) {
            types.add(MatchEventType.CLOCK_UPDATED);
        }
        return types;
    }

    private static MatchEventType statusChange(MatchStatus previous, MatchStatus current) {
        return switch (current) {
            case FINISHED -> MatchEventType.MATCH_FINISHED;
            case LIVE, HALFTIME -> hasStarted(previous)
                    ? MatchEventType.STATUS_CHANGED : MatchEventType.MATCH_STARTED;
            // A match that already started is abandoned, which is not a change of the fixture list.
            case CANCELLED -> hasStarted(previous)
                    ? MatchEventType.STATUS_CHANGED : MatchEventType.MATCH_CANCELLED;
            case SCHEDULED, POSTPONED -> hasStarted(previous)
                    ? MatchEventType.STATUS_CHANGED : MatchEventType.MATCH_RESCHEDULED;
        };
    }

    private static boolean hasStarted(MatchStatus status) {
        return status.isInPlay() || status == MatchStatus.FINISHED;
    }

    /** Going from no score to 0-0 is not a change, and neither is a score that is missing now. */
    private static boolean scoreChanged(MatchSnapshot previous, MatchSnapshot current) {
        if (current.homeScore() == null) {
            return false;
        }
        int previousHome = previous.homeScore() == null ? 0 : previous.homeScore();
        int previousAway = previous.awayScore() == null ? 0 : previous.awayScore();
        return previousHome != current.homeScore() || previousAway != current.awayScore();
    }

    private static String providerOf(MatchSnapshot match) {
        return match.matchId().substring(0, match.matchId().indexOf(':'));
    }
}
