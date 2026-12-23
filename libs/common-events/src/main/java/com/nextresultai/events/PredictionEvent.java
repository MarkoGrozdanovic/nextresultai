package com.nextresultai.events;

import java.time.Instant;

/**
 * A live prediction that changed, as sent to {@link Topics#PREDICTION_EVENTS}.
 *
 * <p>It is complete, so a consumer needs no earlier events. The same event can arrive twice; the
 * match id and the time together identify it.
 *
 * @param version           version of the JSON format, at least 1
 * @param matchId           id with the provider, for example {@code "sim:7"}, required
 * @param occurredAt        time of the match event that caused it, required
 * @param trigger           type of the match event that caused it, required
 * @param homeWin           probability that the home team wins
 * @param draw              probability of a draw
 * @param awayWin           probability that the away team wins
 * @param expectedHomeScore average final score of the home team
 * @param expectedAwayScore average final score of the away team
 * @param likelyHomeScore   home score of the most likely final score
 * @param likelyAwayScore   away score of the most likely final score
 */
public record PredictionEvent(
        int version,
        String matchId,
        Instant occurredAt,
        MatchEventType trigger,
        double homeWin,
        double draw,
        double awayWin,
        double expectedHomeScore,
        double expectedAwayScore,
        int likelyHomeScore,
        int likelyAwayScore) {

    /** The format version of newly created events. Increase it only for breaking changes. */
    public static final int CURRENT_VERSION = 1;

    private static final double TOLERANCE = 1e-6;

    public PredictionEvent {
        if (version < 1) {
            throw new IllegalArgumentException("version must be at least 1, but was " + version);
        }
        Require.notBlank(matchId, "matchId");
        Require.present(occurredAt, "occurredAt");
        Require.present(trigger, "trigger");
        // The negated form also rejects NaN.
        if (!(homeWin >= 0 && draw >= 0 && awayWin >= 0
                && Math.abs(homeWin + draw + awayWin - 1) <= TOLERANCE)) {
            throw new IllegalArgumentException("The probabilities must add up to 1, but were "
                    + homeWin + ", " + draw + " and " + awayWin);
        }
    }
}
