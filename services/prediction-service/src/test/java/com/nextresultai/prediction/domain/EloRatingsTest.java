package com.nextresultai.prediction.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.nextresultai.events.Sport;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class EloRatingsTest {

    private static final Instant FINISHED_AT = Instant.parse("2026-12-19T17:00:00Z");

    @Test
    void equalTeamsExpectAHomeEdgeFromTheHomeAdvantage() {
        // 1 / (1 + 10^(-60/400))
        assertThat(EloRatings.expectedHomeResult(Sport.FOOTBALL, 1500, 1500))
                .isCloseTo(0.5855, within(1e-4));
        assertThat(EloRatings.expectedHomeResult(Sport.BASKETBALL, 1500, 1500))
                .isGreaterThan(EloRatings.expectedHomeResult(Sport.FOOTBALL, 1500, 1500));
    }

    @Test
    void aTeamRated400HigherHasOddsOfTenToOne() {
        assertThat(EloRatings.expectedHomeResult(Sport.FOOTBALL, 1840, 1500))
                .isCloseTo(10.0 / 11, within(1e-9));
    }

    @Test
    void aHomeWinBetweenEqualTeamsGainsKTimesTheSurprise() {
        assertThat(EloRatings.homeRatingChange(Sport.FOOTBALL, 1500, 1500, 1, 0))
                .isCloseTo(20 * (1 - 0.585499), within(1e-4));
    }

    @Test
    void aHomeDrawBetweenEqualTeamsCostsTheHomeTeam() {
        assertThat(EloRatings.homeRatingChange(Sport.FOOTBALL, 1500, 1500, 2, 2)).isNegative();
    }

    @Test
    void anUpsetMovesTheRatingsMoreThanAnExpectedResult() {
        double expectedWin = EloRatings.homeRatingChange(Sport.FOOTBALL, 1700, 1500, 2, 0);
        double upset = EloRatings.homeRatingChange(Sport.FOOTBALL, 1700, 1500, 0, 2);

        assertThat(expectedWin).isPositive();
        assertThat(-upset).isGreaterThan(expectedWin * 3);
    }

    @ParameterizedTest
    @EnumSource
    void noChangeIsLargerThanK(Sport sport) {
        assertThat(EloRatings.homeRatingChange(sport, 1000, 2500, 3, 0))
                .isLessThanOrEqualTo(ModelParameters.K_FACTOR);
        assertThat(EloRatings.homeRatingChange(sport, 2500, 1000, 0, 3))
                .isGreaterThanOrEqualTo(-ModelParameters.K_FACTOR);
    }

    @Test
    void negativeScoresAreRejected() {
        assertThatThrownBy(() -> EloRatings.homeRatingChange(Sport.FOOTBALL, 1500, 1500, -1, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void anUpdateMovesBothTeamsByTheSameAmountAndKeepsTheirSum() {
        TeamRating home = new TeamRating("sim:a", Sport.FOOTBALL, "A", 1520, 3);
        TeamRating away = new TeamRating("sim:b", Sport.FOOTBALL, "B", 1480, 5);

        RatingUpdate update = RatingUpdate.of("sim:1", "sim:39", home, away, 0, 1, FINISHED_AT);
        TeamRating homeAfter = home.afterMatch(update.homeRatingChange(), "A");
        TeamRating awayAfter = away.afterMatch(-update.homeRatingChange(), "B renamed");

        assertThat(update.homeRatingBefore()).isEqualTo(1520);
        assertThat(update.awayRatingBefore()).isEqualTo(1480);
        assertThat(homeAfter.rating()).isLessThan(1520);
        assertThat(homeAfter.rating() + awayAfter.rating()).isCloseTo(3000, within(1e-9));
        assertThat(homeAfter.matchesPlayed()).isEqualTo(4);
        assertThat(awayAfter.matchesPlayed()).isEqualTo(6);
        assertThat(awayAfter.name()).isEqualTo("B renamed");
    }

    @Test
    void teamsOfDifferentSportsCannotBeRated() {
        TeamRating football = TeamRating.initial("sim:a", Sport.FOOTBALL, "A");
        TeamRating basketball = TeamRating.initial("sim:b", Sport.BASKETBALL, "B");

        assertThatThrownBy(() -> RatingUpdate.of(
                "sim:1", "sim:39", football, basketball, 1, 0, FINISHED_AT))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void everyTeamStartsAt1500() {
        assertThat(TeamRating.initial("sim:a", Sport.FOOTBALL, "A"))
                .isEqualTo(new TeamRating("sim:a", Sport.FOOTBALL, "A", 1500, 0));
    }
}
