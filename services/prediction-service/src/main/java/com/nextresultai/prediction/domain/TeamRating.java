package com.nextresultai.prediction.domain;

import com.nextresultai.events.Sport;
import java.util.Objects;

/**
 * The current strength of a team.
 *
 * @param teamId        id with the provider, for example {@code "sim:39-arsenal"}
 * @param name          latest known name
 * @param matchesPlayed number of finished matches that changed the rating
 */
public record TeamRating(String teamId, Sport sport, String name, double rating, int matchesPlayed) {

    public TeamRating {
        Objects.requireNonNull(teamId, "teamId");
        Objects.requireNonNull(sport, "sport");
        Objects.requireNonNull(name, "name");
        if (!Double.isFinite(rating)) {
            throw new IllegalArgumentException("rating must be finite, but was " + rating);
        }
        if (matchesPlayed < 0) {
            throw new IllegalArgumentException(
                    "matchesPlayed must not be negative, but was " + matchesPlayed);
        }
    }

    /** A team that has not finished a match yet. */
    public static TeamRating initial(String teamId, Sport sport, String name) {
        return new TeamRating(teamId, sport, name, ModelParameters.START_RATING, 0);
    }

    /** The rating after one more match, with the name from that match. */
    public TeamRating afterMatch(double change, String currentName) {
        return new TeamRating(teamId, sport, currentName, rating + change, matchesPlayed + 1);
    }
}
