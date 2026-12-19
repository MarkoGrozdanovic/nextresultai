package com.nextresultai.events;

import java.time.Instant;
import java.util.UUID;

/** Valid sample data. It has the same values as {@code contracts/match-event-v1.json}. */
final class TestEvents {

    static final LeagueRef LEAGUE = new LeagueRef("39", "Premier League", "England");
    static final TeamRef HOME = new TeamRef("42", "Arsenal");
    static final TeamRef AWAY = new TeamRef("49", "Chelsea");
    static final Instant KICKOFF = Instant.parse("2026-12-19T15:00:00Z");
    static final Instant OCCURRED_AT = Instant.parse("2026-12-19T16:07:30Z");
    static final UUID EVENT_ID = UUID.fromString("3f2b8c1e-5d4a-4f6b-9a7c-1e2d3c4b5a69");

    private TestEvents() {
    }

    static MatchSnapshot liveMatch() {
        return new MatchSnapshot("api-football:1035045", Sport.FOOTBALL, LEAGUE, KICKOFF,
                HOME, AWAY, 2, 1, MatchStatus.LIVE, "67'");
    }

    static MatchSnapshot scheduledMatch() {
        return new MatchSnapshot("sim:7", Sport.BASKETBALL, LEAGUE, KICKOFF,
                HOME, AWAY, null, null, MatchStatus.SCHEDULED, null);
    }

    static MatchEvent scoreChanged() {
        return new MatchEvent(EVENT_ID, MatchEventType.SCORE_CHANGED, 1, OCCURRED_AT,
                "api-football", liveMatch());
    }
}
