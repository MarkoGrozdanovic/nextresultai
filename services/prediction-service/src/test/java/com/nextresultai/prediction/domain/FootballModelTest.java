package com.nextresultai.prediction.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.nextresultai.events.Sport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FootballModelTest {

    @ParameterizedTest
    @CsvSource({"1500, 1500", "1800, 1300", "1300, 1800", "2500, 900"})
    void probabilitiesAddUpToOne(double home, double away) {
        Forecast forecast = FootballModel.predict(home, away);

        assertThat(forecast.homeWin() + forecast.draw() + forecast.awayWin())
                .isCloseTo(1, within(1e-12));
        assertThat(forecast.homeWin()).isBetween(0.0, 1.0);
        assertThat(forecast.draw()).isBetween(0.0, 1.0);
        assertThat(forecast.awayWin()).isBetween(0.0, 1.0);
    }

    @Test
    void equalTeamsGetTheBaseRatesAndASmallHomeEdge() {
        Forecast forecast = FootballModel.predict(1500, 1500);

        assertThat(forecast.expectedHomeScore()).isEqualTo(1.45);
        assertThat(forecast.expectedAwayScore()).isEqualTo(1.15);
        assertThat(forecast.homeWin()).isCloseTo(0.440, within(0.001));
        assertThat(forecast.draw()).isCloseTo(0.260, within(0.001));
        assertThat(forecast.awayWin()).isCloseTo(0.300, within(0.001));
        assertThat(forecast.likelyHomeScore()).isEqualTo(1);
        assertThat(forecast.likelyAwayScore()).isEqualTo(1);
    }

    @Test
    void theStrongerTeamIsFavoredAtHomeAndAway() {
        Forecast strongAtHome = FootballModel.predict(1700, 1500);
        Forecast strongAway = FootballModel.predict(1500, 1700);

        assertThat(strongAtHome.homeWin()).isGreaterThan(strongAtHome.awayWin());
        assertThat(strongAtHome.expectedHomeScore()).isGreaterThan(1.45);
        assertThat(strongAtHome.expectedAwayScore()).isLessThan(1.15);
        assertThat(strongAtHome.likelyHomeScore()).isGreaterThan(strongAtHome.likelyAwayScore());

        assertThat(strongAway.awayWin()).isGreaterThan(strongAway.homeWin());
    }

    @Test
    void every100PointsMultiplyTheGoalsByTheFactor() {
        Forecast forecast = FootballModel.predict(1600, 1500);

        assertThat(forecast.expectedHomeScore()).isCloseTo(1.45 * 1.2, within(1e-12));
        assertThat(forecast.expectedAwayScore()).isCloseTo(1.15 / 1.2, within(1e-12));
    }

    @Test
    void aLargerGapGivesTheFavoriteAHigherChance() {
        double previous = 0;
        for (int gap = -400; gap <= 400; gap += 100) {
            double homeWin = FootballModel.predict(1500 + gap, 1500).homeWin();
            assertThat(homeWin).isGreaterThan(previous);
            previous = homeWin;
        }
    }

    /** The Poisson model and the Elo formula should roughly agree, or the ratings drift. */
    @ParameterizedTest
    @CsvSource({"1500, 1500", "1600, 1500", "1500, 1650"})
    void theExpectedResultIsCloseToTheEloExpectation(double home, double away) {
        Forecast forecast = FootballModel.predict(home, away);
        double expectedResult = forecast.homeWin() + forecast.draw() / 2;

        assertThat(expectedResult).isCloseTo(
                EloRatings.expectedHomeResult(Sport.FOOTBALL, home, away), within(0.04));
    }
}
