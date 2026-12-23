package com.nextresultai.prediction.domain;

import static com.nextresultai.prediction.domain.ModelParameters.ELO_PER_POINT;
import static com.nextresultai.prediction.domain.ModelParameters.POINT_DIFFERENCE_STD_DEV;

import com.nextresultai.events.Sport;

/**
 * Predicts a basketball match from the Elo ratings.
 *
 * <p>The final point difference is normally distributed around a mean that grows with the rating
 * difference, home advantage included. The total points come from the league, so the expected
 * score is the total split by the expected difference. There are no draws, because a tie goes to
 * overtime.
 */
public final class BasketballModel {

    private BasketballModel() {
    }

    /**
     * @param expectedTotalPoints average total points of both teams in the league, see
     *                            {@link ModelParameters#DEFAULT_TOTAL_POINTS}
     */
    public static Forecast predict(double homeRating, double awayRating, double expectedTotalPoints) {
        if (!(expectedTotalPoints > 0)) {
            throw new IllegalArgumentException(
                    "expectedTotalPoints must be positive, but was " + expectedTotalPoints);
        }
        double margin = (homeRating + EloRatings.homeAdvantage(Sport.BASKETBALL) - awayRating)
                / ELO_PER_POINT;
        // Only with rating differences of thousands of points could a score become negative.
        double homePoints = Math.max(0, (expectedTotalPoints + margin) / 2);
        double awayPoints = Math.max(0, (expectedTotalPoints - margin) / 2);
        return forecast(homePoints, awayPoints, margin, POINT_DIFFERENCE_STD_DEV);
    }

    /**
     * Predicts the final score of a match in play: the current score plus the points of the
     * remaining time. The point difference of that time is a sum of many independent attacks, so
     * its standard deviation shrinks with the square root of the time.
     *
     * @param preMatch       forecast made before the match, whose expected points are used
     * @param remainingShare share of the regular time still to play, from 0 to 1; not 0 if the
     *                       score is tied, because then an overtime follows
     */
    public static Forecast predictLive(
            Forecast preMatch, double remainingShare, int homeScore, int awayScore) {
        if (remainingShare == 0) {
            if (homeScore == awayScore) {
                throw new IllegalArgumentException("A tied match cannot be over");
            }
            return Forecast.ofResult(homeScore, awayScore);
        }
        double homePoints = homeScore + preMatch.expectedHomeScore() * remainingShare;
        double awayPoints = awayScore + preMatch.expectedAwayScore() * remainingShare;
        return forecast(homePoints, awayPoints, homePoints - awayPoints,
                POINT_DIFFERENCE_STD_DEV * Math.sqrt(remainingShare));
    }

    private static Forecast forecast(
            double homePoints, double awayPoints, double margin, double standardDeviation) {
        double homeWin = normalCdf(margin / standardDeviation);
        int likelyHome = (int) Math.round(homePoints);
        int likelyAway = (int) Math.round(awayPoints);
        if (likelyHome == likelyAway) {
            // A basketball match cannot end in a tie, so the favorite gets the extra point.
            if (margin >= 0) {
                likelyHome++;
            } else {
                likelyAway++;
            }
        }
        return new Forecast(homeWin, 0, 1 - homeWin, homePoints, awayPoints, likelyHome, likelyAway);
    }

    /**
     * The cumulative standard normal distribution, from the error function approximation 7.1.26
     * of Abramowitz and Stegun. Its error is below 1.5e-7, far less than the model's own.
     */
    static double normalCdf(double z) {
        double x = Math.abs(z) / Math.sqrt(2);
        double t = 1 / (1 + 0.3275911 * x);
        double polynomial = t * (0.254829592 + t * (-0.284496736
                + t * (1.421413741 + t * (-1.453152027 + t * 1.061405429))));
        double erf = 1 - polynomial * Math.exp(-x * x);
        return z >= 0 ? (1 + erf) / 2 : (1 - erf) / 2;
    }
}
