package com.nextresultai.prediction.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class BasketballModelTest {

    @Test
    void equalTeamsGiveTheHomeTeamItsAdvantageInPoints() {
        Forecast forecast = BasketballModel.predict(1500, 1500, 160);

        double margin = 100.0 / 28;
        assertThat(forecast.expectedHomeScore()).isCloseTo(80 + margin / 2, within(1e-9));
        assertThat(forecast.expectedAwayScore()).isCloseTo(80 - margin / 2, within(1e-9));
        assertThat(forecast.homeWin())
                .isCloseTo(BasketballModel.normalCdf(margin / 12), within(1e-12))
                .isCloseTo(0.617, within(0.001));
        assertThat(forecast.likelyHomeScore()).isEqualTo(82);
        assertThat(forecast.likelyAwayScore()).isEqualTo(78);
    }

    @ParameterizedTest
    @CsvSource({"1500, 1500", "1800, 1300", "1300, 1800"})
    void thereAreNoDrawsAndTheProbabilitiesAddUpToOne(double home, double away) {
        Forecast forecast = BasketballModel.predict(home, away, 200);

        assertThat(forecast.draw()).isZero();
        assertThat(forecast.homeWin() + forecast.awayWin()).isCloseTo(1, within(1e-12));
        assertThat(forecast.expectedHomeScore() + forecast.expectedAwayScore())
                .isCloseTo(200, within(1e-9));
    }

    @Test
    void theStrongerTeamIsFavoredEvenAway() {
        Forecast forecast = BasketballModel.predict(1400, 1600, 160);

        assertThat(forecast.awayWin()).isGreaterThan(forecast.homeWin());
        assertThat(forecast.likelyAwayScore()).isGreaterThan(forecast.likelyHomeScore());
    }

    @Test
    void anEvenMatchStillHasAWinnerInTheMostLikelyScore() {
        // The away team is better by exactly the home advantage.
        Forecast forecast = BasketballModel.predict(1400, 1500, 200);

        assertThat(forecast.expectedHomeScore()).isCloseTo(100, within(1e-9));
        assertThat(forecast.homeWin()).isCloseTo(0.5, within(1e-6));
        assertThat(forecast.likelyHomeScore()).isNotEqualTo(forecast.likelyAwayScore());
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, -10, Double.NaN})
    void theTotalPointsMustBePositive(double total) {
        assertThatThrownBy(() -> BasketballModel.predict(1500, 1500, total))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @CsvSource({"0, 0.5", "1, 0.841345", "-1, 0.158655", "1.96, 0.975002", "-3, 0.001350"})
    void theNormalDistributionIsAccurate(double z, double expected) {
        assertThat(BasketballModel.normalCdf(z)).isCloseTo(expected, within(1e-6));
    }
}
