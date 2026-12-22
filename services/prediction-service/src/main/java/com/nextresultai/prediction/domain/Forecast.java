package com.nextresultai.prediction.domain;

/**
 * What a model expects of one match.
 *
 * @param homeWin           probability that the home team wins
 * @param draw              probability of a draw, always 0 in basketball
 * @param awayWin           probability that the away team wins
 * @param expectedHomeScore average goals or points of the home team
 * @param expectedAwayScore average goals or points of the away team
 * @param likelyHomeScore   home score of the most likely final score
 * @param likelyAwayScore   away score of the most likely final score
 */
public record Forecast(
        double homeWin,
        double draw,
        double awayWin,
        double expectedHomeScore,
        double expectedAwayScore,
        int likelyHomeScore,
        int likelyAwayScore) {

    private static final double TOLERANCE = 1e-9;

    public Forecast {
        requireProbability(homeWin, "homeWin");
        requireProbability(draw, "draw");
        requireProbability(awayWin, "awayWin");
        if (Math.abs(homeWin + draw + awayWin - 1) > TOLERANCE) {
            throw new IllegalArgumentException("The probabilities must add up to 1, but were "
                    + homeWin + ", " + draw + " and " + awayWin);
        }
        if (!(expectedHomeScore >= 0 && expectedAwayScore >= 0)) {
            throw new IllegalArgumentException("Expected scores must not be negative, but were "
                    + expectedHomeScore + " and " + expectedAwayScore);
        }
        if (likelyHomeScore < 0 || likelyAwayScore < 0) {
            throw new IllegalArgumentException("The most likely score must not be negative, but was "
                    + likelyHomeScore + "-" + likelyAwayScore);
        }
    }

    private static void requireProbability(double value, String name) {
        // Also false for NaN.
        if (!(value >= 0 && value <= 1)) {
            throw new IllegalArgumentException(name + " must be between 0 and 1, but was " + value);
        }
    }
}
