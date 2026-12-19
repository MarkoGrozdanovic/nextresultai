package com.nextresultai.events;

import static com.nextresultai.events.TestEvents.AWAY;
import static com.nextresultai.events.TestEvents.HOME;
import static com.nextresultai.events.TestEvents.KICKOFF;
import static com.nextresultai.events.TestEvents.LEAGUE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class MatchSnapshotTest {

    private static final String ID = "sim:7";
    private static final Sport SPORT = Sport.FOOTBALL;
    private static final MatchStatus STATUS = MatchStatus.LIVE;

    @ParameterizedTest(name = "{0}")
    @MethodSource
    void requiresField(String field, ThrowingCallable creation) {
        assertThatIllegalArgumentException()
                .isThrownBy(creation)
                .withMessage(field + " is required");
    }

    static Stream<Arguments> requiresField() {
        return Stream.of(
                missing("matchId", () -> new MatchSnapshot(
                        null, SPORT, LEAGUE, KICKOFF, HOME, AWAY, 0, 0, STATUS, null)),
                missing("sport", () -> new MatchSnapshot(
                        ID, null, LEAGUE, KICKOFF, HOME, AWAY, 0, 0, STATUS, null)),
                missing("league", () -> new MatchSnapshot(
                        ID, SPORT, null, KICKOFF, HOME, AWAY, 0, 0, STATUS, null)),
                missing("kickoff", () -> new MatchSnapshot(
                        ID, SPORT, LEAGUE, null, HOME, AWAY, 0, 0, STATUS, null)),
                missing("home", () -> new MatchSnapshot(
                        ID, SPORT, LEAGUE, KICKOFF, null, AWAY, 0, 0, STATUS, null)),
                missing("away", () -> new MatchSnapshot(
                        ID, SPORT, LEAGUE, KICKOFF, HOME, null, 0, 0, STATUS, null)),
                missing("status", () -> new MatchSnapshot(
                        ID, SPORT, LEAGUE, KICKOFF, HOME, AWAY, 0, 0, null, null)));
    }

    private static Arguments missing(String field, ThrowingCallable creation) {
        return arguments(field, creation);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1035045", ":7", "sim:", "sim: 7"})
    void rejectsMatchIdWithoutProviderAndId(String matchId) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new MatchSnapshot(
                        matchId, SPORT, LEAGUE, KICKOFF, HOME, AWAY, 0, 0, STATUS, null))
                .withMessage("matchId must look like 'provider:id', but was '" + matchId + "'");
    }

    @Test
    void allowsMissingScoresAndClock() {
        MatchSnapshot match = TestEvents.scheduledMatch();

        assertThat(match.homeScore()).isNull();
        assertThat(match.awayScore()).isNull();
        assertThat(match.clock()).isNull();
    }

    @Test
    void rejectsOnlyOneScore() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> withScore(1, null))
                .withMessage("homeScore and awayScore must be both set or both null");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> withScore(null, 1))
                .withMessage("homeScore and awayScore must be both set or both null");
    }

    @Test
    void rejectsNegativeScores() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> withScore(-1, 0))
                .withMessage("homeScore must not be negative, but was -1");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> withScore(0, -1))
                .withMessage("awayScore must not be negative, but was -1");
    }

    private static MatchSnapshot withScore(Integer homeScore, Integer awayScore) {
        return new MatchSnapshot(
                ID, SPORT, LEAGUE, KICKOFF, HOME, AWAY, homeScore, awayScore, STATUS, null);
    }
}
