package com.nextresultai.match.domain;

import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.MatchSnapshot;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * A match as described by the newest event that was applied to it.
 *
 * <p>Every event carries the full state of the match, so applying one replaces the whole snapshot
 * and the event type makes no difference. An event that is not newer than the last applied one
 * changes nothing. This covers repeated events and events that arrive late.
 *
 * @param snapshot    state of the match
 * @param lastEventAt time of the last applied event, in microseconds
 */
public record Match(MatchSnapshot snapshot, Instant lastEventAt) {

    public Match {
        Objects.requireNonNull(snapshot, "snapshot");
        // PostgreSQL stores microseconds. With nanoseconds, a repeated event would look newer than
        // the stored time of the same event.
        lastEventAt = lastEventAt.truncatedTo(ChronoUnit.MICROS);
    }

    /** Creates a match from the first event that is seen for it, whatever its type. */
    public static Match from(MatchEvent event) {
        return new Match(event.match(), event.occurredAt());
    }

    public String id() {
        return snapshot.matchId();
    }

    /** Returns the match after the event, or this same object if the event is not newer. */
    public Match apply(MatchEvent event) {
        if (!id().equals(event.match().matchId())) {
            throw new IllegalArgumentException("Cannot apply an event of match "
                    + event.match().matchId() + " to match " + id());
        }
        Match updated = from(event);
        return updated.lastEventAt.isAfter(lastEventAt) ? updated : this;
    }
}
