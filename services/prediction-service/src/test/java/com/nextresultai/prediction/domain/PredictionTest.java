package com.nextresultai.prediction.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nextresultai.events.Sport;
import java.time.Instant;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PredictionTest {

    private static final Instant NOW = Instant.parse("2026-12-19T12:00:00.123456789Z");

    @Test
    void footballUsesThePoissonModel() {
        Prediction prediction = Prediction.create("sim:1", Sport.FOOTBALL,
                team(Sport.FOOTBALL, 1600), team(Sport.FOOTBALL, 1450),
                OptionalDouble.empty(), NOW);

        assertThat(prediction.forecast()).isEqualTo(FootballModel.predict(1600, 1450));
        assertThat(prediction.homeRating()).isEqualTo(1600);
        assertThat(prediction.awayRating()).isEqualTo(1450);
        assertThat(prediction.modelVersion()).isEqualTo("elo-poisson-v1");
        assertThat(prediction.createdAt()).isEqualTo("2026-12-19T12:00:00.123456Z");
    }

    @Test
    void basketballUsesTheLeagueAverageOfTotalPoints() {
        Prediction prediction = Prediction.create("sim:1", Sport.BASKETBALL,
                team(Sport.BASKETBALL, 1500), team(Sport.BASKETBALL, 1500),
                OptionalDouble.of(210), NOW);

        assertThat(prediction.forecast()).isEqualTo(BasketballModel.predict(1500, 1500, 210));
    }

    @Test
    void basketballWithoutFinishedMatchesInTheLeagueExpects160Points() {
        Prediction prediction = Prediction.create("sim:1", Sport.BASKETBALL,
                team(Sport.BASKETBALL, 1500), team(Sport.BASKETBALL, 1500),
                OptionalDouble.empty(), NOW);

        Forecast forecast = prediction.forecast();
        assertThat(forecast.expectedHomeScore() + forecast.expectedAwayScore()).isEqualTo(160);
    }

    @ParameterizedTest
    @CsvSource({
            "0.5, 0.2, 0.2, 1, 1, 1, 1",     // sum is not 1
            "1.2, 0, -0.2, 1, 1, 1, 1",      // outside 0 to 1
            "NaN, 0.5, 0.5, 1, 1, 1, 1",
            "0.5, 0.2, 0.3, -1, 1, 1, 1",    // negative expected score
            "0.5, 0.2, 0.3, 1, 1, 1, -1",    // negative most likely score
    })
    void anImpossibleForecastIsRejected(double homeWin, double draw, double awayWin,
            double expectedHome, double expectedAway, int likelyHome, int likelyAway) {
        assertThatThrownBy(() -> new Forecast(homeWin, draw, awayWin,
                expectedHome, expectedAway, likelyHome, likelyAway))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static TeamRating team(Sport sport, double rating) {
        return new TeamRating("sim:" + rating, sport, "Team", rating, 10);
    }
}
