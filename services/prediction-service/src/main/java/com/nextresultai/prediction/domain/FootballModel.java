package com.nextresultai.prediction.domain;

import static com.nextresultai.prediction.domain.ModelParameters.BASE_AWAY_GOALS;
import static com.nextresultai.prediction.domain.ModelParameters.BASE_HOME_GOALS;
import static com.nextresultai.prediction.domain.ModelParameters.GOAL_FACTOR_PER_100_ELO;
import static com.nextresultai.prediction.domain.ModelParameters.MAX_GOALS;

/**
 * Predicts a football match from the Elo ratings with a Poisson model.
 *
 * <p>Each team scores a Poisson-distributed number of goals, independent of the other team. The
 * rating difference shifts the average goals away from the base rates. The base rates already
 * contain the home advantage, so the difference here is without it.
 */
public final class FootballModel {

    private FootballModel() {
    }

    public static Forecast predict(double homeRating, double awayRating) {
        double factor = Math.pow(GOAL_FACTOR_PER_100_ELO, (homeRating - awayRating) / 100);
        return forecast(BASE_HOME_GOALS * factor, BASE_AWAY_GOALS / factor, 0, 0);
    }

    /**
     * Predicts the final score of a match in play: the current score plus the goals of the
     * remaining time.
     *
     * @param preMatch       forecast made before the match, whose expected goals are used
     * @param remainingShare share of the regular and added time still to play, from 0 to 1
     */
    public static Forecast predictLive(
            Forecast preMatch, double remainingShare, int homeScore, int awayScore) {
        return forecast(preMatch.expectedHomeScore() * remainingShare,
                preMatch.expectedAwayScore() * remainingShare, homeScore, awayScore);
    }

    /** Adds Poisson-distributed goals with the given averages to the current score. */
    private static Forecast forecast(
            double homeGoals, double awayGoals, int homeScore, int awayScore) {
        double[] home = poisson(homeGoals);
        double[] away = poisson(awayGoals);

        double total = 0;
        double homeWin = 0;
        double draw = 0;
        double awayWin = 0;
        double likeliest = -1;
        int likelyHome = homeScore;
        int likelyAway = awayScore;
        for (int h = 0; h <= MAX_GOALS; h++) {
            for (int a = 0; a <= MAX_GOALS; a++) {
                double p = home[h] * away[a];
                total += p;
                int finalHome = homeScore + h;
                int finalAway = awayScore + a;
                if (finalHome > finalAway) {
                    homeWin += p;
                } else if (finalHome == finalAway) {
                    draw += p;
                } else {
                    awayWin += p;
                }
                if (p > likeliest) {
                    likeliest = p;
                    likelyHome = finalHome;
                    likelyAway = finalAway;
                }
            }
        }
        // Scores above MAX_GOALS are left out, so the matrix holds a little less than 1.
        return new Forecast(homeWin / total, draw / total, awayWin / total,
                homeScore + homeGoals, awayScore + awayGoals, likelyHome, likelyAway);
    }

    /** Returns the probabilities of 0 to {@link ModelParameters#MAX_GOALS} goals. */
    private static double[] poisson(double mean) {
        double[] p = new double[MAX_GOALS + 1];
        p[0] = Math.exp(-mean);
        for (int k = 1; k <= MAX_GOALS; k++) {
            p[k] = p[k - 1] * mean / k;
        }
        return p;
    }
}
