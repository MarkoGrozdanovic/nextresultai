package com.nextresultai.prediction.domain;

import static com.nextresultai.prediction.domain.ModelParameters.BASKETBALL_PERIODS;
import static com.nextresultai.prediction.domain.ModelParameters.OVERTIME_MINUTES;

import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.events.MatchStatus;
import java.util.Optional;
import java.util.OptionalDouble;

/** Updates the forecast made before a match with its current score and clock. */
public final class LiveForecast {

    private LiveForecast() {
    }

    /**
     * Returns the forecast for the current state, or the real result if the match is over. It is
     * empty if the match is neither in play nor finished, or if its score or clock is not known.
     */
    public static Optional<Forecast> of(Forecast preMatch, MatchSnapshot match) {
        if (match.homeScore() == null) {
            return Optional.empty();
        }
        if (match.status() == MatchStatus.FINISHED) {
            return Optional.of(Forecast.ofResult(match.homeScore(), match.awayScore()));
        }
        if (!match.status().isInPlay()) {
            return Optional.empty();
        }
        String clock = match.status() == MatchStatus.HALFTIME ? GameClock.HALFTIME : match.clock();
        return switch (match.sport()) {
            case FOOTBALL -> football(preMatch, match, clock);
            case BASKETBALL -> basketball(preMatch, match, clock);
        };
    }

    private static Optional<Forecast> football(
            Forecast preMatch, MatchSnapshot match, String clock) {
        OptionalDouble share = GameClock.footballRemainingShare(clock);
        return share.isEmpty() ? Optional.empty() : Optional.of(FootballModel.predictLive(
                preMatch, share.getAsDouble(), match.homeScore(), match.awayScore()));
    }

    private static Optional<Forecast> basketball(
            Forecast preMatch, MatchSnapshot match, String clock) {
        int periodMinutes = ModelParameters.basketballPeriodMinutes(match.league().name());
        OptionalDouble share = GameClock.basketballRemainingShare(clock, periodMinutes);
        if (share.isEmpty()) {
            return Optional.empty();
        }
        double remaining = share.getAsDouble();
        if (remaining == 0 && match.homeScore().equals(match.awayScore())) {
            // The break before an overtime: the match cannot end here.
            remaining = OVERTIME_MINUTES / (double) (BASKETBALL_PERIODS * periodMinutes);
        }
        return Optional.of(BasketballModel.predictLive(
                preMatch, remaining, match.homeScore(), match.awayScore()));
    }
}
