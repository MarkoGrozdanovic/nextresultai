package com.nextresultai.ingestion.adapter.simulator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.nextresultai.events.MatchStatus;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class FootballTimelineTest {

    private static final long LONG_AFTER_THE_END = 10 * 3600;

    private final MatchTimeline match = new FootballTimeline(new Random(42));

    @Test
    void goesThroughBothHalves() {
        List<MatchStatus> stages = LongStream.range(0, LONG_AFTER_THE_END)
                .mapToObj(second -> match.stateAt(second).status())
                .toList();

        assertThat(withoutRepeats(stages)).containsExactly(MatchStatus.LIVE,
                MatchStatus.HALFTIME, MatchStatus.LIVE, MatchStatus.FINISHED);
    }

    @Test
    void clockShowsRunningMinuteAndStoppageTime() {
        List<String> clocks = withoutRepeats(LongStream.range(0, LONG_AFTER_THE_END)
                .mapToObj(second -> String.valueOf(match.stateAt(second).clock()))
                .toList());

        assertThat(clocks).startsWith("1'", "2'", "3'")
                .containsSubsequence("45'", "45+1'", "HT", "46'", "90'", "90+1'", "90+2'")
                .endsWith("null");
    }

    @Test
    void scoreNeverGoesDownAndStaysTheSameAtHalftime() {
        MatchState previous = match.stateAt(0);
        for (long second = 1; second < LONG_AFTER_THE_END; second++) {
            MatchState current = match.stateAt(second);
            assertThat(current.homeScore()).isGreaterThanOrEqualTo(previous.homeScore());
            assertThat(current.awayScore()).isGreaterThanOrEqualTo(previous.awayScore());
            if (previous.status() == MatchStatus.HALFTIME) {
                assertThat(current.homeScore()).isEqualTo(previous.homeScore());
                assertThat(current.awayScore()).isEqualTo(previous.awayScore());
            }
            previous = current;
        }
    }

    @Test
    void averageNumberOfGoalsIsRealistic() {
        double average = IntStream.range(0, 2000)
                .mapToObj(seed -> new FootballTimeline(new Random(seed)))
                .map(timeline -> timeline.stateAt(LONG_AFTER_THE_END))
                .mapToInt(result -> result.homeScore() + result.awayScore())
                .average().orElseThrow();

        assertThat(average).isCloseTo(2.7, within(0.3));
    }

    private static <T> List<T> withoutRepeats(List<T> values) {
        return IntStream.range(0, values.size())
                .filter(i -> i == 0 || !values.get(i).equals(values.get(i - 1)))
                .mapToObj(values::get)
                .toList();
    }
}
