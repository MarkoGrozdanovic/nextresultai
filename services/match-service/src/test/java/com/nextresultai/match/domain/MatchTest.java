package com.nextresultai.match.domain;

import static com.nextresultai.match.TestMatchEvents.KICKOFF;
import static com.nextresultai.match.TestMatchEvents.event;
import static com.nextresultai.match.TestMatchEvents.finished;
import static com.nextresultai.match.TestMatchEvents.live;
import static com.nextresultai.match.TestMatchEvents.scheduled;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.MatchEventType;
import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.events.MatchStatus;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class MatchTest {

    private static final String ID = "sim:7";
    private static final Instant LATER = KICKOFF.plusSeconds(60);

    private final Match match =
            Match.from(event(MatchEventType.MATCH_STARTED, KICKOFF, live(ID, 0, 0, "1'")));

    @ParameterizedTest
    @EnumSource
    void everyEventTypeCanCreateAMatch(MatchEventType type) {
        MatchSnapshot snapshot = snapshotAfter(type);

        assertThat(Match.from(event(type, KICKOFF, snapshot)))
                .isEqualTo(new Match(snapshot, KICKOFF));
    }

    @ParameterizedTest
    @EnumSource
    void newerEventOfEveryTypeReplacesTheState(MatchEventType type) {
        MatchSnapshot snapshot = snapshotAfter(type);

        assertThat(match.apply(event(type, LATER, snapshot)))
                .isEqualTo(new Match(snapshot, LATER));
    }

    @ParameterizedTest
    @EnumSource
    void olderEventOfEveryTypeChangesNothing(MatchEventType type) {
        MatchEvent older = event(type, KICKOFF.minusMillis(1), snapshotAfter(type));

        assertThat(match.apply(older)).isSameAs(match);
    }

    @Test
    void repeatedEventChangesNothing() {
        MatchEvent goal = event(MatchEventType.SCORE_CHANGED, LATER, live(ID, 1, 0, "2'"));
        Match afterGoal = match.apply(goal);

        assertThat(afterGoal.apply(goal)).isSameAs(afterGoal);
    }

    /** PostgreSQL returns the time without the nanoseconds that the event still has. */
    @Test
    void repeatedEventChangesNothingAfterItsTimeWasStoredInMicroseconds() {
        Instant micros = Instant.parse("2026-12-19T15:01:00.123456Z");
        MatchEvent goal = event(
                MatchEventType.SCORE_CHANGED, micros.plusNanos(789), live(ID, 1, 0, "2'"));
        assertThat(match.apply(goal).lastEventAt()).isEqualTo(micros);

        Match stored = new Match(goal.match(), micros);
        assertThat(stored.apply(goal)).isSameAs(stored);
    }

    /** One poll of the ingestion service can find a goal and the end of the match together. */
    @Test
    void eventsOfTheSamePollGiveTheSameStateInAnyOrder() {
        MatchSnapshot end = finished(ID, 1, 0);
        MatchEvent goal = event(MatchEventType.SCORE_CHANGED, LATER, end);
        MatchEvent finish = event(MatchEventType.MATCH_FINISHED, LATER, end);

        assertThat(match.apply(goal).apply(finish)).isEqualTo(new Match(end, LATER));
        assertThat(match.apply(finish).apply(goal)).isEqualTo(new Match(end, LATER));
    }

    @Test
    void newerEventCanCorrectAFinishedMatch() {
        Match ended = Match.from(event(MatchEventType.MATCH_FINISHED, KICKOFF, finished(ID, 2, 0)));

        Match corrected =
                ended.apply(event(MatchEventType.SCORE_CHANGED, LATER, finished(ID, 1, 0)));

        assertThat(corrected.snapshot()).isEqualTo(finished(ID, 1, 0));
    }

    @Test
    void rejectsEventOfAnotherMatch() {
        MatchEvent other = event(MatchEventType.SCORE_CHANGED, LATER, live("sim:8", 1, 0, "2'"));

        assertThatIllegalArgumentException()
                .isThrownBy(() -> match.apply(other))
                .withMessage("Cannot apply an event of match sim:8 to match sim:7");
    }

    @ParameterizedTest
    @CsvSource({"SCHEDULED, 3", "LIVE, 4", "HALFTIME, 4"})
    void becomesStaleWhenTheKickoffIsTooLongAgo(MatchStatus status, int hours) {
        Match open = new Match(withStatus(scheduled(ID), status), KICKOFF);
        Instant limit = KICKOFF.plus(Duration.ofHours(hours));

        assertThat(open.isStale(KICKOFF.minusSeconds(60))).isFalse();
        assertThat(open.isStale(limit)).isFalse();
        assertThat(open.isStale(limit.plusMillis(1))).isTrue();
    }

    @ParameterizedTest
    @EnumSource(names = {"FINISHED", "POSTPONED", "CANCELLED"})
    void isNeverStaleWithoutAnOpenEnd(MatchStatus status) {
        Match closed = new Match(withStatus(scheduled(ID), status), KICKOFF);

        assertThat(closed.isStale(KICKOFF.plus(Duration.ofDays(30)))).isFalse();
    }

    private static MatchSnapshot snapshotAfter(MatchEventType type) {
        return switch (type) {
            case MATCH_SCHEDULED -> scheduled(ID);
            case MATCH_RESCHEDULED -> withStatus(scheduled(ID), MatchStatus.POSTPONED);
            case MATCH_CANCELLED -> withStatus(scheduled(ID), MatchStatus.CANCELLED);
            case MATCH_STARTED -> live(ID, 0, 0, "2'");
            case SCORE_CHANGED -> live(ID, 1, 0, "2'");
            case STATUS_CHANGED -> withStatus(live(ID, 0, 0, "HT"), MatchStatus.HALFTIME);
            case CLOCK_UPDATED -> live(ID, 0, 0, "3'");
            case MATCH_FINISHED -> finished(ID, 2, 1);
        };
    }

    private static MatchSnapshot withStatus(MatchSnapshot match, MatchStatus status) {
        return new MatchSnapshot(match.matchId(), match.sport(), match.league(), match.kickoff(),
                match.home(), match.away(), match.homeScore(), match.awayScore(), status,
                match.clock());
    }
}
