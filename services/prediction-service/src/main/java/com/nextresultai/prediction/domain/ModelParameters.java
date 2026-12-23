package com.nextresultai.prediction.domain;

/**
 * Every constant of the prediction model, in one place so that it is easy to tune.
 *
 * <p>Change {@link #MODEL_VERSION} together with any value that changes pre-match predictions, so
 * that stored ones still tell which model made them. Values that only the live model uses do not
 * need a new version. See {@code docs/adr/0010-prediction-model.md}.
 */
public final class ModelParameters {

    /** Stored with every pre-match prediction. One version covers the models of both sports. */
    public static final String MODEL_VERSION = "elo-poisson-v1";

    // Elo ratings, both sports

    /** Rating of a team before its first finished match. The average of all teams stays here. */
    public static final double START_RATING = 1500;

    /**
     * Largest change of a rating in one match. A higher value follows recent form faster, a lower
     * one is less shaken by surprises.
     */
    public static final double K_FACTOR = 20;

    /** Rating points added to the home team when its chance to win is computed. */
    public static final double FOOTBALL_HOME_ADVANTAGE_ELO = 60;

    /** Basketball has a larger home advantage than football. */
    public static final double BASKETBALL_HOME_ADVANTAGE_ELO = 100;

    /** A team rated this many points higher has odds of ten to one to win (the Elo scale). */
    public static final double ELO_SCALE = 400;

    // Football: Poisson model of goals

    /** Average goals of the home team when both teams are rated the same. */
    public static final double BASE_HOME_GOALS = 1.45;

    /** Average goals of the away team when both teams are rated the same. */
    public static final double BASE_AWAY_GOALS = 1.15;

    /**
     * Every 100 rating points of difference multiply the expected goals of the stronger team by
     * this factor and divide those of the weaker team by it. With 1.2, the Poisson probabilities
     * stay close to what the Elo formula itself expects.
     */
    public static final double GOAL_FACTOR_PER_100_ELO = 1.2;

    /** Highest number of goals per team in the score matrix. More is too rare to matter. */
    public static final int MAX_GOALS = 10;

    /** Regular time of a match. */
    public static final int FOOTBALL_MINUTES = 90;

    /**
     * Added time expected at the end of a match. During the match, the expected goals shrink with
     * the share of regular and added time that is left.
     */
    public static final int FOOTBALL_ADDED_MINUTES = 4;

    /**
     * Least time left while a match is in play, because the real added time is not known. A lead is
     * therefore never certain before the final whistle.
     */
    public static final int FOOTBALL_MIN_MINUTES_LEFT = 1;

    // Basketball: normal distribution of the point difference

    /** Rating points that are worth one point of expected winning margin. */
    public static final double ELO_PER_POINT = 28;

    /** Standard deviation of the final point difference around the expected one. */
    public static final double POINT_DIFFERENCE_STD_DEV = 12;

    /** Number of the last finished matches of a league whose average total points is used. */
    public static final int TOTAL_POINTS_WINDOW = 50;

    /** Expected total points of both teams in a league without finished matches yet. */
    public static final double DEFAULT_TOTAL_POINTS = 160;

    /** Number of periods in regular time. */
    public static final int BASKETBALL_PERIODS = 4;

    /** Length of an overtime, the same in every league. */
    public static final int OVERTIME_MINUTES = 5;

    private static final int NBA_PERIOD_MINUTES = 12;
    private static final int DEFAULT_PERIOD_MINUTES = 10;

    private ModelParameters() {
    }

    /** Length of a period. Leagues are known by name, because each provider has its own ids. */
    public static int basketballPeriodMinutes(String leagueName) {
        return "NBA".equalsIgnoreCase(leagueName) ? NBA_PERIOD_MINUTES : DEFAULT_PERIOD_MINUTES;
    }
}
