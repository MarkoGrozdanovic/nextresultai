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
        double homeGoals = BASE_HOME_GOALS * factor;
        double awayGoals = BASE_AWAY_GOALS / factor;
        double[] home = poisson(homeGoals);
        double[] away = poisson(awayGoals);

        double total = 0;
        double homeWin = 0;
        double draw = 0;
        double likeliest = -1;
        int likelyHome = 0;
        int likelyAway = 0;
        for (int h = 0; h <= MAX_GOALS; h++) {
            for (int a = 0; a <= MAX_GOALS; a++) {
                double p = home[h] * away[a];
                total += p;
                if (h > a) {
                    homeWin += p;
                } else if (h == a) {
                    draw += p;
                }
                if (p > likeliest) {
                    likeliest = p;
                    likelyHome = h;
                    likelyAway = a;
                }
            }
        }
        // Scores above MAX_GOALS are left out, so the matrix holds a little less than 1.
        homeWin /= total;
        draw /= total;
        return new Forecast(homeWin, draw, 1 - homeWin - draw,
                homeGoals, awayGoals, likelyHome, likelyAway);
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
