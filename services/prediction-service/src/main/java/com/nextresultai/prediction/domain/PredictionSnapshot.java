package com.nextresultai.prediction.domain;

import com.nextresultai.events.MatchEventType;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * The live prediction of a match at one moment, a point of its timeline.
 *
 * @param occurredAt time of the match event that caused it, in microseconds
 * @param trigger    type of the match event that caused it
 */
public record PredictionSnapshot(
        String matchId, Instant occurredAt, MatchEventType trigger, Forecast forecast) {

    /**
     * The clock alone adds a snapshot only if a probability moved by this much. It keeps the
     * timeline small and does not change any prediction, so it is not in {@link ModelParameters}.
     */
    static final double MIN_PROBABILITY_CHANGE = 0.02;

    public PredictionSnapshot {
        Objects.requireNonNull(matchId, "matchId");
        Objects.requireNonNull(trigger, "trigger");
        Objects.requireNonNull(forecast, "forecast");
        // PostgreSQL stores microseconds. A repeated event must not look newer than its own row.
        occurredAt = occurredAt.truncatedTo(ChronoUnit.MICROS);
    }

    /**
     * Tells whether this snapshot belongs on the timeline after the given last one. Several events
     * of one poll have the same time and the same match state, so only the first of them counts.
     */
    public boolean isWorthStoringAfter(PredictionSnapshot last) {
        if (!occurredAt.isAfter(last.occurredAt)) {
            return false;
        }
        return trigger != MatchEventType.CLOCK_UPDATED
                || forecast.largestProbabilityChange(last.forecast) >= MIN_PROBABILITY_CHANGE;
    }
}
