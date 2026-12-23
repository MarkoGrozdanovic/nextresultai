package com.nextresultai.ingestion.domain;

import static com.nextresultai.events.MatchEventType.CLOCK_UPDATED;
import static com.nextresultai.events.MatchEventType.MATCH_CANCELLED;
import static com.nextresultai.events.MatchEventType.MATCH_FINISHED;
import static com.nextresultai.events.MatchEventType.MATCH_RESCHEDULED;
import static com.nextresultai.events.MatchEventType.MATCH_SCHEDULED;
import static com.nextresultai.events.MatchEventType.MATCH_STARTED;
import static com.nextresultai.events.MatchEventType.SCORE_CHANGED;
import static com.nextresultai.events.MatchEventType.STATUS_CHANGED;
import static com.nextresultai.ingestion.TestMatches.KICKOFF;
import static com.nextresultai.ingestion.TestMatches.finished;
import static com.nextresultai.ingestion.TestMatches.live;
import static com.nextresultai.ingestion.TestMatches.scheduled;
import static com.nextresultai.ingestion.TestMatches.scheduledAt;
import static com.nextresultai.ingestion.TestMatches.withId;
import static com.nextresultai.ingestion.TestMatches.withScore;
import static com.nextresultai.ingestion.TestMatches.withoutScore;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.MatchEventType;
import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.events.MatchStatus;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class MatchChangeDetectorTest {

    private static final Instant NOW = Instant.parse("2026-12-19T16:00:00Z");

    private final MatchChangeDetector detector = new MatchChangeDetector();

    @ParameterizedTest(name = "{0}")
    @MethodSource
    void detectsChange(String change, MatchSnapshot previous, MatchSnapshot current,
            List<MatchEventType> expected) {
        assertThat(detector.detect(previous, current, NOW))
                .extracting(MatchEvent::type)
                .isEqualTo(expected);
    }

    static Stream<Arguments> detectsChange() {
        MatchSnapshot halftime = withScore(1, 0, MatchStatus.HALFTIME, "HT");
        MatchSnapshot postponed = withoutScore(MatchStatus.POSTPONED);
        MatchSnapshot cancelled = withoutScore(MatchStatus.CANCELLED);
        MatchSnapshot moved = scheduledAt(KICKOFF.plusSeconds(3600));
        return Stream.of(
                // First time seen
                change("new fixture", null, scheduled(), MATCH_SCHEDULED),
                change("new match in play", null, live(2, 1, "60'"), MATCH_STARTED),
                change("new match at halftime", null, halftime, MATCH_STARTED),
                change("new finished match", null, finished(2, 1), MATCH_FINISHED),
                change("new postponed match", null, postponed, MATCH_RESCHEDULED),
                change("new cancelled match", null, cancelled, MATCH_CANCELLED),

                // Fixture list
                change("kickoff moved", scheduled(), moved, MATCH_RESCHEDULED),
                change("postponed", scheduled(), postponed, MATCH_RESCHEDULED),
                change("scheduled again", postponed, moved, MATCH_RESCHEDULED),
                change("cancelled", scheduled(), cancelled, MATCH_CANCELLED),

                // In play
                change("kickoff", scheduled(), live(0, 0, "1'"), MATCH_STARTED),
                change("kickoff and goal", scheduled(), live(0, 1, "4'"),
                        MATCH_STARTED, SCORE_CHANGED),
                change("clock", live(1, 0, "20'"), live(1, 0, "21'"), CLOCK_UPDATED),
                change("home goal", live(1, 0, "20'"), live(2, 0, "21'"), SCORE_CHANGED),
                change("away goal", live(1, 0, "20'"), live(1, 1, "20'"), SCORE_CHANGED),
                change("goal taken back", live(1, 0, "20'"), live(0, 0, "22'"), SCORE_CHANGED),
                change("halftime", live(1, 0, "45'"), halftime, STATUS_CHANGED),
                change("goal and halftime", live(0, 0, "45'"), halftime,
                        SCORE_CHANGED, STATUS_CHANGED),
                change("second half", halftime, live(1, 0, "46'"), STATUS_CHANGED),
                change("abandoned", live(1, 0, "20'"),
                        withScore(1, 0, MatchStatus.CANCELLED, null), STATUS_CHANGED),
                change("interrupted", live(1, 0, "20'"),
                        withScore(1, 0, MatchStatus.POSTPONED, null), STATUS_CHANGED),

                // End
                change("finished", live(1, 0, "90'"), finished(1, 0), MATCH_FINISHED),
                change("goal and end", live(1, 0, "90'"), finished(2, 0),
                        SCORE_CHANGED, MATCH_FINISHED),
                change("whole match missed", scheduled(), finished(2, 1),
                        MATCH_STARTED, SCORE_CHANGED, MATCH_FINISHED),
                change("whole match without goals missed", scheduled(), finished(0, 0),
                        MATCH_STARTED, MATCH_FINISHED),
                change("result corrected", finished(1, 0), finished(1, 1), SCORE_CHANGED),
                change("resumed after the end", finished(1, 0), live(1, 0, "90+5'"),
                        STATUS_CHANGED),

                // No event
                change("same fixture", scheduled(), scheduled()),
                change("same live state", live(1, 0, "20'"), live(1, 0, "20'")),
                change("same result", finished(1, 0), finished(1, 0)),
                change("0-0 instead of no score",
                        withoutScore(MatchStatus.LIVE), live(0, 0, null)),
                change("score missing", live(1, 0, null), withoutScore(MatchStatus.LIVE)));
    }

    private static Arguments change(String name, MatchSnapshot previous, MatchSnapshot current,
            MatchEventType... expected) {
        return arguments(name, previous, current, List.of(expected));
    }

    @Test
    void eventCarriesCurrentStateTimeAndProvider() {
        MatchSnapshot current = withId("api-football:12", live(1, 0, "21'"));

        MatchEvent event = detector.detect(
                withId("api-football:12", live(0, 0, "20'")), current, NOW).getFirst();

        assertThat(event.match()).isEqualTo(current);
        assertThat(event.occurredAt()).isEqualTo(NOW);
        assertThat(event.source()).isEqualTo("api-football");
    }

    @Test
    void rejectsDifferentMatches() {
        assertThatIllegalArgumentException().isThrownBy(
                () -> detector.detect(scheduled(), withId("sim:8", scheduled()), NOW));
    }
}
