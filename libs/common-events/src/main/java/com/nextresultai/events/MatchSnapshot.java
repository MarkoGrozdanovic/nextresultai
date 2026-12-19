package com.nextresultai.events;

import java.time.Instant;
import java.util.regex.Pattern;

/**
 * The complete state of a match at one moment.
 *
 * <p>The scores are either both set or both {@code null}. {@code null} means that there is no
 * score yet, which is not the same as 0-0.
 *
 * @param matchId   id prefixed with the provider, for example {@code "api-football:1035045"} or
 *                  {@code "sim:7"}, required
 * @param sport     sport, required
 * @param league    league, required
 * @param kickoff   planned start time, required
 * @param home      home team, required
 * @param away      away team, required
 * @param homeScore score of the home team, or {@code null}
 * @param awayScore score of the away team, or {@code null}
 * @param status    stage of the match, required
 * @param clock     match clock as display text, for example {@code "67'"}, or {@code null}
 */
public record MatchSnapshot(
        String matchId,
        Sport sport,
        LeagueRef league,
        Instant kickoff,
        TeamRef home,
        TeamRef away,
        Integer homeScore,
        Integer awayScore,
        MatchStatus status,
        String clock) {

    private static final Pattern MATCH_ID = Pattern.compile("[^:\\s]+:\\S+");

    public MatchSnapshot {
        Require.notBlank(matchId, "matchId");
        if (!MATCH_ID.matcher(matchId).matches()) {
            throw new IllegalArgumentException(
                    "matchId must look like 'provider:id', but was '" + matchId + "'");
        }
        Require.present(sport, "sport");
        Require.present(league, "league");
        Require.present(kickoff, "kickoff");
        Require.present(home, "home");
        Require.present(away, "away");
        Require.present(status, "status");
        if ((homeScore == null) != (awayScore == null)) {
            throw new IllegalArgumentException(
                    "homeScore and awayScore must be both set or both null");
        }
        requireNotNegative(homeScore, "homeScore");
        requireNotNegative(awayScore, "awayScore");
    }

    private static void requireNotNegative(Integer score, String field) {
        if (score != null && score < 0) {
            throw new IllegalArgumentException(field + " must not be negative, but was " + score);
        }
    }
}
