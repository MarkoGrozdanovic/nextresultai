package com.nextresultai.prediction.application.port;

import com.nextresultai.events.Sport;
import com.nextresultai.prediction.domain.RatingUpdate;
import com.nextresultai.prediction.domain.TeamRating;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Stores the team ratings and the finished matches that changed them. The write methods must be
 * called in one transaction.
 */
public interface RatingRepository {

    /** Finds a rating and locks it until the end of the transaction. Empty for a new team. */
    Optional<TeamRating> findForUpdate(String teamId);

    /** Inserts or updates the rating. */
    void save(TeamRating rating);

    /** Tells whether the result of the match has already changed the ratings. */
    boolean isApplied(String matchId);

    /** Inserts the update. Fails if the match already has one. */
    void add(RatingUpdate update);

    /** Average total points of the league's last finished matches, or empty if it has none. */
    OptionalDouble averageTotalPoints(String leagueId, int lastMatches);

    /** The highest rated teams, best first. A {@code null} sport means all sports. */
    List<TeamRating> findTop(Sport sport, int limit);
}
