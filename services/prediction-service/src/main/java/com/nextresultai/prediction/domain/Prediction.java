package com.nextresultai.prediction.domain;

import com.nextresultai.events.Sport;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.OptionalDouble;

/**
 * The prediction of one match, made once and then kept.
 *
 * @param homeRating   rating of the home team when the prediction was made
 * @param awayRating   rating of the away team when the prediction was made
 * @param modelVersion version of the model that made it, see {@link ModelParameters#MODEL_VERSION}
 * @param createdAt    when it was made, in microseconds
 */
public record Prediction(
        String matchId,
        Sport sport,
        double homeRating,
        double awayRating,
        Forecast forecast,
        String modelVersion,
        Instant createdAt) {

    public Prediction {
        Objects.requireNonNull(matchId, "matchId");
        Objects.requireNonNull(sport, "sport");
        Objects.requireNonNull(forecast, "forecast");
        Objects.requireNonNull(modelVersion, "modelVersion");
        // PostgreSQL stores microseconds, so a stored prediction equals the one that was made.
        createdAt = createdAt.truncatedTo(ChronoUnit.MICROS);
    }

    /**
     * Predicts a match with the model of its sport.
     *
     * @param averageTotalPoints average total points of the league's last finished matches, or
     *                           empty if there are none; used only for basketball
     */
    public static Prediction create(String matchId, Sport sport, TeamRating home, TeamRating away,
            OptionalDouble averageTotalPoints, Instant now) {
        Forecast forecast = switch (sport) {
            case FOOTBALL -> FootballModel.predict(home.rating(), away.rating());
            case BASKETBALL -> BasketballModel.predict(home.rating(), away.rating(),
                    averageTotalPoints.orElse(ModelParameters.DEFAULT_TOTAL_POINTS));
        };
        return new Prediction(matchId, sport, home.rating(), away.rating(), forecast,
                ModelParameters.MODEL_VERSION, now);
    }
}
