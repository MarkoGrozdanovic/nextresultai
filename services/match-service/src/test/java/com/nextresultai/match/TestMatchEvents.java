package com.nextresultai.match;

import com.nextresultai.events.LeagueRef;
import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.MatchEventType;
import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.events.MatchStatus;
import com.nextresultai.events.Sport;
import com.nextresultai.events.TeamRef;
import java.time.Instant;

/** Sample states and events of football matches. */
public final class TestMatchEvents {

    public static final Instant KICKOFF = Instant.parse("2026-12-19T15:00:00Z");

    private TestMatchEvents() {
    }

    public static MatchSnapshot scheduled(String matchId) {
        return match(matchId, null, null, MatchStatus.SCHEDULED, null);
    }

    public static MatchSnapshot live(String matchId, int homeScore, int awayScore, String clock) {
        return match(matchId, homeScore, awayScore, MatchStatus.LIVE, clock);
    }

    public static MatchSnapshot finished(String matchId, int homeScore, int awayScore) {
        return match(matchId, homeScore, awayScore, MatchStatus.FINISHED, null);
    }

    public static MatchEvent event(MatchEventType type, Instant occurredAt, MatchSnapshot match) {
        return MatchEvent.create(type, occurredAt, "test", match);
    }

    private static MatchSnapshot match(String matchId, Integer homeScore, Integer awayScore,
            MatchStatus status, String clock) {
        return new MatchSnapshot(matchId, Sport.FOOTBALL,
                new LeagueRef("39", "Premier League", "England"), KICKOFF,
                new TeamRef("42", "Arsenal"), new TeamRef("49", "Chelsea"),
                homeScore, awayScore, status, clock);
    }
}
