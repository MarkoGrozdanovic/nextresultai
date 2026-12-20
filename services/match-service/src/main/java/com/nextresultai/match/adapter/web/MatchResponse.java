package com.nextresultai.match.adapter.web;

import com.nextresultai.events.LeagueRef;
import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.events.Sport;
import com.nextresultai.events.TeamRef;
import com.nextresultai.match.domain.Match;
import java.time.Instant;

/**
 * A match as the API shows it. League and team ids start with the provider, like the match id.
 *
 * @param homeScore score of the home team, or {@code null} if there is no score yet
 * @param awayScore score of the away team, or {@code null} if there is no score yet
 * @param clock     match clock as display text, or {@code null}
 */
record MatchResponse(
        String id,
        Sport sport,
        League league,
        Instant kickoff,
        Team home,
        Team away,
        Integer homeScore,
        Integer awayScore,
        Status status,
        String clock) {

    record League(String id, String name, String country) {
    }

    record Team(String id, String name) {
    }

    /** The values of {@code MatchStatus}, and {@code UNKNOWN} for a stale match. */
    enum Status {
        SCHEDULED,
        LIVE,
        HALFTIME,
        FINISHED,
        POSTPONED,
        CANCELLED,
        UNKNOWN
    }

    /** A stale match keeps its last known score, but not its clock. */
    static MatchResponse from(Match match, Instant now) {
        MatchSnapshot snapshot = match.snapshot();
        String prefix = Match.providerPrefix(match.id());
        LeagueRef league = snapshot.league();
        boolean stale = match.isStale(now);
        return new MatchResponse(
                match.id(),
                snapshot.sport(),
                new League(prefix + league.id(), league.name(), league.country()),
                snapshot.kickoff(),
                team(prefix, snapshot.home()),
                team(prefix, snapshot.away()),
                snapshot.homeScore(),
                snapshot.awayScore(),
                stale ? Status.UNKNOWN : Status.valueOf(snapshot.status().name()),
                stale ? null : snapshot.clock());
    }

    private static Team team(String prefix, TeamRef team) {
        return new Team(prefix + team.id(), team.name());
    }
}
