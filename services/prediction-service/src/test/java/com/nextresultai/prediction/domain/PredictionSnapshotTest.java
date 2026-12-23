package com.nextresultai.prediction.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.nextresultai.events.MatchEventType;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class PredictionSnapshotTest {

    private static final Instant TIME = Instant.parse("2026-12-19T15:30:00Z");
    private static final PredictionSnapshot LAST =
            snapshot(TIME, MatchEventType.SCORE_CHANGED, 0.5);

    @Test
    void theClockAloneNeedsAChangeOfTwoPercentagePoints() {
        Instant later = TIME.plusSeconds(60);

        assertThat(snapshot(later, MatchEventType.CLOCK_UPDATED, 0.515).isWorthStoringAfter(LAST))
                .isFalse();
        assertThat(snapshot(later, MatchEventType.CLOCK_UPDATED, 0.525).isWorthStoringAfter(LAST))
                .isTrue();
        assertThat(snapshot(later, MatchEventType.CLOCK_UPDATED, 0.475).isWorthStoringAfter(LAST))
                .isTrue();
    }

    @Test
    void aScoreOrStatusChangeIsAlwaysStored() {
        Instant later = TIME.plusSeconds(60);

        assertThat(snapshot(later, MatchEventType.SCORE_CHANGED, 0.5).isWorthStoringAfter(LAST))
                .isTrue();
        assertThat(snapshot(later, MatchEventType.STATUS_CHANGED, 0.5).isWorthStoringAfter(LAST))
                .isTrue();
    }

    @Test
    void aRepeatedOrOlderEventIsNotStored() {
        // The nanoseconds are lost in the database and must not make the event look newer.
        assertThat(snapshot(TIME.plusNanos(999), MatchEventType.SCORE_CHANGED, 0.9)
                .isWorthStoringAfter(LAST)).isFalse();
        assertThat(snapshot(TIME.minusSeconds(1), MatchEventType.SCORE_CHANGED, 0.9)
                .isWorthStoringAfter(LAST)).isFalse();
    }

    private static PredictionSnapshot snapshot(Instant time, MatchEventType type, double homeWin) {
        return new PredictionSnapshot(
                "sim:1", time, type, new Forecast(homeWin, 0, 1 - homeWin, 1, 1, 1, 1));
    }
}
