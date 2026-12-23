package com.nextresultai.prediction;

import com.nextresultai.events.LeagueRef;
import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.MatchEventType;
import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.events.MatchStatus;
import com.nextresultai.events.Sport;
import com.nextresultai.events.TeamRef;
import java.time.Instant;

/**
 * Sample events. Football matches are Arsenal (home, {@code sim:42}) against Chelsea ({@code
 * sim:49}) in {@code sim:39}, basketball matches Lakers ({@code sim:1}) against Celtics ({@code
 * sim:2}) in {@code sim:nba}.
 */
public final class TestMatchEvents {

    public static final Instant KICKOFF = Instant.parse("2026-12-19T15:00:00Z");

    private TestMatchEvents() {
    }

    public static MatchEvent scheduled(String matchId) {
        return event(MatchEventType.MATCH_SCHEDULED, KICKOFF.minusSeconds(3600),
                football(matchId, null, null, MatchStatus.SCHEDULED));
    }

    public static MatchEvent finished(String matchId, int homeScore, int awayScore) {
        return event(MatchEventType.MATCH_FINISHED, KICKOFF.plusSeconds(6600),
                football(matchId, homeScore, awayScore, MatchStatus.FINISHED));
    }

    /** A football event in play. It happens at the minute that its clock shows. */
    public static MatchEvent live(
            MatchEventType type, String matchId, int homeScore, int awayScore, int minute) {
        return event(type, KICKOFF.plusSeconds(60L * minute),
                football(matchId, homeScore, awayScore, MatchStatus.LIVE, minute + "'"));
    }

    public static MatchEvent basketballScheduled(String matchId) {
        return event(MatchEventType.MATCH_SCHEDULED, KICKOFF.minusSeconds(3600),
                basketball(matchId, null, null, MatchStatus.SCHEDULED));
    }

    public static MatchEvent basketballFinished(String matchId, int homeScore, int awayScore) {
        return event(MatchEventType.MATCH_FINISHED, KICKOFF.plusSeconds(9000),
                basketball(matchId, homeScore, awayScore, MatchStatus.FINISHED));
    }

    public static MatchEvent event(MatchEventType type, Instant occurredAt, MatchSnapshot match) {
        return MatchEvent.create(type, occurredAt, "test", match);
    }

    public static MatchSnapshot football(
            String matchId, Integer homeScore, Integer awayScore, MatchStatus status) {
        return football(matchId, homeScore, awayScore, status, null);
    }

    public static MatchSnapshot football(String matchId, Integer homeScore, Integer awayScore,
            MatchStatus status, String clock) {
        return new MatchSnapshot(matchId, Sport.FOOTBALL,
                new LeagueRef("39", "Premier League", "England"), KICKOFF,
                new TeamRef("42", "Arsenal"), new TeamRef("49", "Chelsea"),
                homeScore, awayScore, status, clock);
    }

    private static MatchSnapshot basketball(
            String matchId, Integer homeScore, Integer awayScore, MatchStatus status) {
        return basketball(matchId, homeScore, awayScore, status, null);
    }

    public static MatchSnapshot basketball(String matchId, Integer homeScore, Integer awayScore,
            MatchStatus status, String clock) {
        return new MatchSnapshot(matchId, Sport.BASKETBALL,
                new LeagueRef("nba", "NBA", "USA"), KICKOFF,
                new TeamRef("1", "Lakers"), new TeamRef("2", "Celtics"),
                homeScore, awayScore, status, clock);
    }
}
