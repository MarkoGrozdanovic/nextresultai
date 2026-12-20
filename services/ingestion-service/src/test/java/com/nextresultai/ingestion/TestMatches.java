package com.nextresultai.ingestion;

import com.nextresultai.events.LeagueRef;
import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.events.MatchStatus;
import com.nextresultai.events.Sport;
import com.nextresultai.events.TeamRef;
import java.time.Instant;

/** Sample states of one football match. */
public final class TestMatches {

    public static final String ID = "sim:7";
    public static final Instant KICKOFF = Instant.parse("2026-12-19T15:00:00Z");

    private TestMatches() {
    }

    public static MatchSnapshot scheduled() {
        return match(ID, KICKOFF, null, null, MatchStatus.SCHEDULED, null);
    }

    public static MatchSnapshot scheduledAt(Instant kickoff) {
        return match(ID, kickoff, null, null, MatchStatus.SCHEDULED, null);
    }

    public static MatchSnapshot withoutScore(MatchStatus status) {
        return match(ID, KICKOFF, null, null, status, null);
    }

    public static MatchSnapshot live(int homeScore, int awayScore, String clock) {
        return withScore(homeScore, awayScore, MatchStatus.LIVE, clock);
    }

    public static MatchSnapshot finished(int homeScore, int awayScore) {
        return withScore(homeScore, awayScore, MatchStatus.FINISHED, null);
    }

    public static MatchSnapshot withScore(
            int homeScore, int awayScore, MatchStatus status, String clock) {
        return match(ID, KICKOFF, homeScore, awayScore, status, clock);
    }

    public static MatchSnapshot withId(String matchId, MatchSnapshot match) {
        return match(matchId, match.kickoff(), match.homeScore(), match.awayScore(),
                match.status(), match.clock());
    }

    private static MatchSnapshot match(String matchId, Instant kickoff, Integer homeScore,
            Integer awayScore, MatchStatus status, String clock) {
        return new MatchSnapshot(matchId, Sport.FOOTBALL,
                new LeagueRef("39", "Premier League", "England"), kickoff,
                new TeamRef("42", "Arsenal"), new TeamRef("49", "Chelsea"),
                homeScore, awayScore, status, clock);
    }
}
