package com.nextresultai.prediction.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class GameClockTest {

    @ParameterizedTest
    @CsvSource(quoteCharacter = '"', value = {
        "1', 93", "45', 49", "45+3', 49", "HT, 49", "46', 48", "67', 27", "89', 5",
        "90', 4", "90+1', 3", "90+3', 1", "90+4', 1", "90+7', 1",
        "105', 1"})
    void footballMinutesLeftWithFourOfAddedTime(String clock, int minutesLeft) {
        assertThat(GameClock.footballRemainingShare(clock).orElseThrow() * 94)
                .isCloseTo(minutesLeft, within(1e-9));
    }

    @ParameterizedTest
    @CsvSource({
        "Q1 12:00, 12, 2880", "Q2 02:18, 12, 1578", "HT, 12, 1440", "Q4 00:01, 12, 1",
        "Q1 10:00, 10, 2400", "Q2 02:18, 10, 1338", "Q2 00:00, 10, 1200", "HT, 10, 1200",
        "Q4 00:00, 10, 0", "OT 05:00, 10, 300", "OT2 00:30, 10, 30",
        // More than a period holds, so the length of the period counts.
        "Q1 12:00, 10, 2400"})
    void basketballSecondsLeft(String clock, int periodMinutes, int secondsLeft) {
        assertThat(GameClock.basketballRemainingShare(clock, periodMinutes).orElseThrow()
                * 4 * periodMinutes * 60).isCloseTo(secondsLeft, within(1e-9));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "live", "-5'", "Q5 01:00", "Q2 02:75"})
    void anUnknownClockHasNoShare(String clock) {
        assertThat(GameClock.footballRemainingShare(clock)).isEmpty();
        assertThat(GameClock.basketballRemainingShare(clock, 10)).isEmpty();
    }
}
