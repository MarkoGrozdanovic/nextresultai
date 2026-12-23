package com.nextresultai.prediction.domain;

import com.nextresultai.events.Sport;
import java.time.Instant;
import java.util.Objects;

/**
 * The change of both ratings by one finished match. Each match has at most one, which makes the
 * update idempotent.
 *
 * @param leagueId         id with the provider, for example {@code "sim:nba"}
 * @param homeRatingChange what the home team gained; the away team lost the same
 * @param finishedAt       time of the event that reported the final score
 */
public record RatingUpdate(
        String matchId,
        Sport sport,
        String leagueId,
        String homeTeamId,
        String awayTeamId,
        int homeScore,
        int awayScore,
        double homeRatingBefore,
        double awayRatingBefore,
        double homeRatingChange,
        Instant finishedAt) {

    public RatingUpdate {
        Objects.requireNonNull(matchId, "matchId");
        Objects.requireNonNull(sport, "sport");
        Objects.requireNonNull(leagueId, "leagueId");
        Objects.requireNonNull(homeTeamId, "homeTeamId");
        Objects.requireNonNull(awayTeamId, "awayTeamId");
        Objects.requireNonNull(finishedAt, "finishedAt");
    }

    /** Applies the final score to the ratings of both teams. */
    public static RatingUpdate of(String matchId, String leagueId, TeamRating home,
            TeamRating away, int homeScore, int awayScore, Instant finishedAt) {
        if (home.sport() != away.sport()) {
            throw new IllegalArgumentException("A " + home.sport() + " team cannot play a "
                    + away.sport() + " team");
        }
        double change = EloRatings.homeRatingChange(
                home.sport(), home.rating(), away.rating(), homeScore, awayScore);
        return new RatingUpdate(matchId, home.sport(), leagueId, home.teamId(), away.teamId(),
                homeScore, awayScore, home.rating(), away.rating(), change, finishedAt);
    }
}
