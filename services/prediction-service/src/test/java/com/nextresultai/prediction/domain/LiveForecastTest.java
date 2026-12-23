package com.nextresultai.prediction.domain;

import static com.nextresultai.prediction.TestMatchEvents.basketball;
import static com.nextresultai.prediction.TestMatchEvents.football;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.nextresultai.events.MatchStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class LiveForecastTest {

    private static final Forecast FOOTBALL = FootballModel.predict(1500, 1500);
    private static final Forecast BASKETBALL = BasketballModel.predict(1500, 1500, 200);

    @Test
    void aLateFootballLeadIsAlmostWon() {
        Forecast forecast = footballAt("85'", 1, 0);

        assertThat(forecast.homeWin()).isGreaterThan(0.9);
        assertThat(forecast.likelyHomeScore()).isEqualTo(1);
        assertThat(forecast.likelyAwayScore()).isZero();
    }

    @Test
    void aOneGoalLeadInAddedTimeIsHighButNotCertain() {
        assertThat(footballAt("90+1'", 1, 0).homeWin()).isBetween(0.95, 0.99);
        assertThat(footballAt("90+1'", 0, 1).awayWin()).isBetween(0.95, 0.99);
    }

    @ParameterizedTest
    @ValueSource(strings = {"90+4'", "90+7'", "90+15'"})
    void aLeadIsNeverCertainBeforeTheFinalWhistle(String clock) {
        assertThat(footballAt(clock, 1, 0).homeWin()).isBetween(0.98, 0.995);
        assertThat(footballAt(clock, 0, 1).awayWin()).isBetween(0.98, 0.995);
        assertThat(finished(1, 0).homeWin()).isEqualTo(1);
    }

    @Test
    void aGoallessMatchInMinute89IsVeryLikelyADraw() {
        assertThat(footballAt("89'", 0, 0).draw()).isGreaterThan(0.85);
    }

    @Test
    void halftimeAddsTheExpectedGoalsOfTheRemainingTimeToTheScore() {
        Forecast forecast = LiveForecast.of(FOOTBALL,
                football("sim:1", 1, 2, MatchStatus.HALFTIME, null)).orElseThrow();

        assertThat(forecast.expectedHomeScore()).isCloseTo(1 + 1.45 * 49 / 94, within(1e-9));
        assertThat(forecast.expectedAwayScore()).isCloseTo(2 + 1.15 * 49 / 94, within(1e-9));
    }

    @Test
    void aHugeFootballLeadKeepsValidProbabilities() {
        Forecast forecast = footballAt("20'", 12, 0);

        assertThat(forecast.homeWin()).isEqualTo(1);
        assertThat(forecast.awayWin()).isZero();
    }

    @Test
    void aBigLateBasketballLeadIsNearlyCertain() {
        assertThat(basketballAt("Q4 02:00", 100, 80).homeWin()).isGreaterThan(0.999);
        assertThat(basketballAt("Q4 02:00", 80, 100).awayWin()).isGreaterThan(0.999);
    }

    @Test
    void theSameBasketballLeadIsWorthMoreLater() {
        assertThat(basketballAt("Q4 05:00", 85, 80).homeWin())
                .isGreaterThan(basketballAt("Q1 05:00", 15, 10).homeWin());
    }

    @Test
    void basketballAddsThePointsOfTheRemainingTime() {
        Forecast forecast = basketballAt("HT", 50, 60);

        assertThat(forecast.expectedHomeScore() + forecast.expectedAwayScore())
                .isCloseTo(110 + 100, within(1e-9));
        // Half of the pre-match margin is still to come.
        double margin = -10 + 100.0 / 28 / 2;
        assertThat(forecast.homeWin()).isCloseTo(
                BasketballModel.normalCdf(margin / (12 * Math.sqrt(0.5))), within(1e-9));
    }

    @Test
    void aTieAtTheEndOfRegularTimeIsDecidedInOvertime() {
        Forecast forecast = basketballAt("Q4 00:00", 90, 90);

        assertThat(forecast.homeWin()).isBetween(0.5, 0.6);
        assertThat(forecast.draw()).isZero();
        assertThat(forecast.expectedHomeScore()).isGreaterThan(95);
        assertThat(basketballAt("Q4 00:00", 91, 90).homeWin()).isEqualTo(1);
    }

    @Test
    void aFinishedMatchIsCertain() {
        assertThat(finished(2, 1)).isEqualTo(new Forecast(1, 0, 0, 2, 1, 2, 1));
        assertThat(finished(1, 1)).isEqualTo(new Forecast(0, 1, 0, 1, 1, 1, 1));
        assertThat(finished(0, 3)).isEqualTo(new Forecast(0, 0, 1, 0, 3, 0, 3));
    }

    @ParameterizedTest
    @EnumSource(names = {"SCHEDULED", "POSTPONED", "CANCELLED"})
    void aMatchThatIsNotPlayedHasNoLiveForecast(MatchStatus status) {
        assertThat(LiveForecast.of(FOOTBALL, football("sim:1", 1, 0, status, "50'"))).isEmpty();
    }

    @Test
    void aMissingScoreOrClockGivesNoLiveForecast() {
        assertThat(LiveForecast.of(FOOTBALL,
                football("sim:1", null, null, MatchStatus.LIVE, "50'"))).isEmpty();
        assertThat(LiveForecast.of(FOOTBALL,
                football("sim:1", 1, 0, MatchStatus.LIVE, null))).isEmpty();
        assertThat(LiveForecast.of(FOOTBALL,
                football("sim:1", null, null, MatchStatus.FINISHED, null))).isEmpty();
    }

    @Test
    void onlyTheNbaPlaysTwelveMinutePeriods() {
        assertThat(ModelParameters.basketballPeriodMinutes("NBA")).isEqualTo(12);
        assertThat(ModelParameters.basketballPeriodMinutes("Liga ACB")).isEqualTo(10);
    }

    private static Forecast footballAt(String clock, int homeScore, int awayScore) {
        return LiveForecast.of(FOOTBALL,
                football("sim:1", homeScore, awayScore, MatchStatus.LIVE, clock)).orElseThrow();
    }

    private static Forecast basketballAt(String clock, int homeScore, int awayScore) {
        return LiveForecast.of(BASKETBALL,
                basketball("sim:1", homeScore, awayScore, MatchStatus.LIVE, clock)).orElseThrow();
    }

    private static Forecast finished(int homeScore, int awayScore) {
        return LiveForecast.of(FOOTBALL,
                football("sim:1", homeScore, awayScore, MatchStatus.FINISHED, null)).orElseThrow();
    }
}
