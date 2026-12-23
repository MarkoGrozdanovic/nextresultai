package com.nextresultai.prediction.domain;

import static com.nextresultai.prediction.domain.ModelParameters.BASKETBALL_HOME_ADVANTAGE_ELO;
import static com.nextresultai.prediction.domain.ModelParameters.ELO_SCALE;
import static com.nextresultai.prediction.domain.ModelParameters.FOOTBALL_HOME_ADVANTAGE_ELO;
import static com.nextresultai.prediction.domain.ModelParameters.K_FACTOR;

import com.nextresultai.events.Sport;

/**
 * The Elo rating formulas.
 *
 * <p>After a match, the home team gains what the away team loses, so the average of all ratings
 * never changes. A team gains more for a surprising win than for an expected one.
 */
public final class EloRatings {

    private static final double WIN = 1;
    private static final double DRAW = 0.5;
    private static final double LOSS = 0;

    private EloRatings() {
    }

    /** Rating points that playing at home is worth. */
    public static double homeAdvantage(Sport sport) {
        return switch (sport) {
            case FOOTBALL -> FOOTBALL_HOME_ADVANTAGE_ELO;
            case BASKETBALL -> BASKETBALL_HOME_ADVANTAGE_ELO;
        };
    }

    /**
     * Returns the result that the home team can expect on average, where a win counts 1, a draw 0.5
     * and a loss 0. Between equal teams, this is above 0.5 because of the home advantage.
     */
    public static double expectedHomeResult(Sport sport, double homeRating, double awayRating) {
        double difference = homeRating + homeAdvantage(sport) - awayRating;
        return 1 / (1 + Math.pow(10, -difference / ELO_SCALE));
    }

    /**
     * Returns what the home team gains from a final score. It is negative if the home team did
     * worse than expected. The away team changes by the same amount in the other direction.
     */
    public static double homeRatingChange(
            Sport sport, double homeRating, double awayRating, int homeScore, int awayScore) {
        if (homeScore < 0 || awayScore < 0) {
            throw new IllegalArgumentException(
                    "Scores must not be negative, but were " + homeScore + "-" + awayScore);
        }
        double actual = homeScore > awayScore ? WIN : homeScore == awayScore ? DRAW : LOSS;
        return K_FACTOR * (actual - expectedHomeResult(sport, homeRating, awayRating));
    }
}
