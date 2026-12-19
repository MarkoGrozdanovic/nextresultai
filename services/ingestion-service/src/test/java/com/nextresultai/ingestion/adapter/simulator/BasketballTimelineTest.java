package com.nextresultai.ingestion.adapter.simulator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.nextresultai.events.MatchStatus;
import java.util.Random;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class BasketballTimelineTest {

    private static final int QUARTER = 10 * 60;
    private static final int SHORT_BREAK = 2 * 60;
    private static final int HALFTIME = 15 * 60;
    private static final int THIRD_QUARTER_START = 2 * QUARTER + SHORT_BREAK + HALFTIME;
    private static final int REGULAR_END = THIRD_QUARTER_START + 2 * QUARTER + SHORT_BREAK;
    private static final long LONG_AFTER_THE_END = 10 * 3600;

    private final MatchTimeline match = new BasketballTimeline(new Random(42), 10);

    @Test
    void clockCountsDownInEveryQuarter() {
        assertStage(0, MatchStatus.LIVE, "Q1 10:00");
        assertStage(QUARTER - 1, MatchStatus.LIVE, "Q1 00:01");
        assertStage(QUARTER, MatchStatus.LIVE, "Q1 00:00");
        assertStage(QUARTER + SHORT_BREAK, MatchStatus.LIVE, "Q2 10:00");
        assertStage(2 * QUARTER + SHORT_BREAK, MatchStatus.HALFTIME, "HT");
        assertStage(THIRD_QUARTER_START, MatchStatus.LIVE, "Q3 10:00");
        assertStage(THIRD_QUARTER_START + 288, MatchStatus.LIVE, "Q3 05:12");
        assertStage(REGULAR_END - 1, MatchStatus.LIVE, "Q4 00:01");
    }

    @Test
    void neverEndsTiedAndPlaysOvertimeInstead() {
        assertThat(matches()).allSatisfy(timeline -> {
            MatchState regularEnd = timeline.stateAt(REGULAR_END);
            MatchState result = timeline.stateAt(LONG_AFTER_THE_END);

            assertThat(result.status()).isEqualTo(MatchStatus.FINISHED);
            assertThat(result.homeScore()).isNotEqualTo(result.awayScore());
            if (regularEnd.homeScore() == regularEnd.awayScore()) {
                assertThat(regularEnd.status()).isEqualTo(MatchStatus.LIVE);
                assertThat(timeline.stateAt(REGULAR_END + SHORT_BREAK).clock())
                        .isEqualTo("OT 05:00");
            } else {
                assertThat(regularEnd.status()).isEqualTo(MatchStatus.FINISHED);
            }
        });
        assertThat(matches()).as("some matches need overtime")
                .anyMatch(timeline -> timeline.stateAt(REGULAR_END).status() == MatchStatus.LIVE);
    }

    @Test
    void averageScoreIsRealistic() {
        double average = matches()
                .mapToInt(timeline -> timeline.stateAt(LONG_AFTER_THE_END).homeScore())
                .average().orElseThrow();

        assertThat(average).isCloseTo(90, within(6.0));
    }

    private static Stream<MatchTimeline> matches() {
        return IntStream.range(0, 500)
                .mapToObj(seed -> new BasketballTimeline(new Random(seed), 10));
    }

    private void assertStage(long second, MatchStatus status, String clock) {
        assertThat(match.stateAt(second).status()).isEqualTo(status);
        assertThat(match.stateAt(second).clock()).isEqualTo(clock);
    }
}
