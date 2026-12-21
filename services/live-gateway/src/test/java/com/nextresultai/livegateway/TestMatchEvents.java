package com.nextresultai.livegateway;

import com.nextresultai.events.LeagueRef;
import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.MatchEventType;
import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.events.MatchStatus;
import com.nextresultai.events.Sport;
import com.nextresultai.events.TeamRef;
import java.time.Instant;

/** Sample events of a football match. */
public final class TestMatchEvents {

    public static final Instant OCCURRED_AT = Instant.parse("2026-12-19T16:07:30Z");

    private TestMatchEvents() {
    }

    public static MatchEvent goal(String matchId, int homeScore, int awayScore) {
        return event(matchId, MatchEventType.SCORE_CHANGED,
                homeScore, awayScore, MatchStatus.LIVE, "67'");
    }

    public static MatchEvent withoutScore(String matchId) {
        return event(matchId, MatchEventType.STATUS_CHANGED,
                null, null, MatchStatus.POSTPONED, null);
    }

    private static MatchEvent event(String matchId, MatchEventType type,
            Integer homeScore, Integer awayScore, MatchStatus status, String clock) {
        return MatchEvent.create(type, OCCURRED_AT, "test", new MatchSnapshot(matchId,
                Sport.FOOTBALL, new LeagueRef("39", "Premier League", "England"),
                Instant.parse("2026-12-19T15:00:00Z"),
                new TeamRef("42", "Arsenal"), new TeamRef("49", "Chelsea"),
                homeScore, awayScore, status, clock));
    }
}
