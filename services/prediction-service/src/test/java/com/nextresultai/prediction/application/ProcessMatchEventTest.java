package com.nextresultai.prediction.application;

import static com.nextresultai.prediction.TestMatchEvents.KICKOFF;
import static com.nextresultai.prediction.TestMatchEvents.basketballFinished;
import static com.nextresultai.prediction.TestMatchEvents.basketballScheduled;
import static com.nextresultai.prediction.TestMatchEvents.event;
import static com.nextresultai.prediction.TestMatchEvents.finished;
import static com.nextresultai.prediction.TestMatchEvents.football;
import static com.nextresultai.prediction.TestMatchEvents.live;
import static com.nextresultai.prediction.TestMatchEvents.scheduled;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.MatchEventType;
import com.nextresultai.events.MatchStatus;
import com.nextresultai.events.Sport;
import com.nextresultai.prediction.application.port.PredictionRepository;
import com.nextresultai.prediction.application.port.RatingRepository;
import com.nextresultai.prediction.domain.BasketballModel;
import com.nextresultai.prediction.domain.FootballModel;
import com.nextresultai.prediction.domain.Prediction;
import com.nextresultai.prediction.domain.RatingUpdate;
import com.nextresultai.prediction.domain.TeamRating;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

class ProcessMatchEventTest {

    private static final Instant NOW = KICKOFF.minusSeconds(7200);

    private final InMemoryPredictions predictions = new InMemoryPredictions();
    private final InMemoryRatings ratings = new InMemoryRatings();
    private final TrackLivePrediction livePrediction = mock();
    private final ProcessMatchEvent useCase = new ProcessMatchEvent(
            predictions, ratings, livePrediction, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void theFirstEventPredictsTheMatchFromTheStartRatings() {
        useCase.apply(scheduled("sim:1"));

        Prediction prediction = predictions.stored.get("sim:1");
        assertThat(prediction.homeRating()).isEqualTo(1500);
        assertThat(prediction.awayRating()).isEqualTo(1500);
        assertThat(prediction.forecast()).isEqualTo(FootballModel.predict(1500, 1500));
        assertThat(prediction.createdAt()).isEqualTo(NOW);
        // Teams without a finished match are not stored.
        assertThat(ratings.stored).isEmpty();
    }

    @Test
    void aLiveEventAlsoCreatesThePredictionIfItIsTheFirst() {
        useCase.apply(event(MatchEventType.MATCH_STARTED, KICKOFF,
                football("sim:1", 0, 0, MatchStatus.LIVE)));

        assertThat(predictions.stored).containsKey("sim:1");
        assertThat(ratings.updates).isEmpty();
    }

    @Test
    void theLivePredictionStartsFromThePredictionBeforeTheMatch() {
        useCase.apply(scheduled("sim:1"));
        MatchEvent goal = live(MatchEventType.SCORE_CHANGED, "sim:1", 1, 0, 30);

        useCase.apply(goal);

        verify(livePrediction).update(predictions.stored.get("sim:1"), goal);
    }

    @Test
    void aRescheduledMatchKeepsItsPrediction() {
        useCase.apply(scheduled("sim:1"));
        Prediction first = predictions.stored.get("sim:1");
        ratings.save(new TeamRating("sim:42", Sport.FOOTBALL, "Arsenal", 1700, 10));

        useCase.apply(event(MatchEventType.MATCH_RESCHEDULED, NOW,
                football("sim:1", null, null, MatchStatus.SCHEDULED)));

        assertThat(predictions.stored.get("sim:1")).isSameAs(first);
        assertThat(predictions.adds).isEqualTo(1);
    }

    @Test
    void aFinishedMatchUpdatesBothTeamsOnce() {
        useCase.apply(scheduled("sim:1"));
        useCase.apply(finished("sim:1", 2, 0));
        TeamRating arsenal = ratings.stored.get("sim:42");
        TeamRating chelsea = ratings.stored.get("sim:49");

        useCase.apply(finished("sim:1", 2, 0));

        assertThat(arsenal.rating()).isGreaterThan(1500);
        assertThat(arsenal.rating() + chelsea.rating()).isCloseTo(3000, within(1e-9));
        assertThat(arsenal.matchesPlayed()).isEqualTo(1);
        assertThat(ratings.stored.get("sim:42")).isEqualTo(arsenal);
        assertThat(ratings.stored.get("sim:49")).isEqualTo(chelsea);
        assertThat(ratings.updates).hasSize(1);
        RatingUpdate update = ratings.updates.getFirst();
        assertThat(update.leagueId()).isEqualTo("sim:39");
        assertThat(update.homeTeamId()).isEqualTo("sim:42");
        assertThat(update.finishedAt()).isEqualTo(finished("sim:1", 2, 0).occurredAt());
    }

    @Test
    void aMatchFirstSeenWhenItIsOverIsPredictedFromTheRatingsBeforeIt() {
        useCase.apply(finished("sim:1", 3, 0));

        assertThat(predictions.stored.get("sim:1").homeRating()).isEqualTo(1500);
        assertThat(ratings.stored.get("sim:42").rating()).isGreaterThan(1500);
    }

    @Test
    void theNextMatchIsPredictedFromTheNewRatings() {
        useCase.apply(finished("sim:1", 3, 0));
        double arsenal = ratings.stored.get("sim:42").rating();
        double chelsea = ratings.stored.get("sim:49").rating();

        useCase.apply(scheduled("sim:2"));

        Prediction next = predictions.stored.get("sim:2");
        assertThat(next.homeRating()).isEqualTo(arsenal);
        assertThat(next.awayRating()).isEqualTo(chelsea);
        assertThat(next.forecast().homeWin())
                .isGreaterThan(predictions.stored.get("sim:1").forecast().homeWin());
    }

    @Test
    void aFinishedMatchWithoutAScoreChangesNoRating() {
        useCase.apply(event(MatchEventType.MATCH_FINISHED, KICKOFF,
                football("sim:1", null, null, MatchStatus.FINISHED)));

        assertThat(ratings.updates).isEmpty();
        assertThat(ratings.stored).isEmpty();
    }

    @Test
    void aBasketballPredictionUsesTheTotalPointsOfTheLeague() {
        useCase.apply(basketballFinished("sim:10", 110, 100));
        useCase.apply(basketballFinished("sim:11", 95, 105));

        useCase.apply(basketballScheduled("sim:12"));

        Prediction prediction = predictions.stored.get("sim:12");
        assertThat(ratings.averageQueries).containsOnly("sim:nba");
        assertThat(prediction.forecast()).isEqualTo(BasketballModel.predict(
                prediction.homeRating(), prediction.awayRating(), 205));
    }

    @Test
    void theProviderPrefixEndsWithTheFirstColon() {
        assertThat(ProcessMatchEvent.providerPrefix("api-football:1035045"))
                .isEqualTo("api-football:");
        assertThat(ProcessMatchEvent.providerPrefix("sim:a:b")).isEqualTo("sim:");
    }

    private static final class InMemoryPredictions implements PredictionRepository {

        final Map<String, Prediction> stored = new HashMap<>();
        int adds;

        @Override
        public void add(Prediction prediction) {
            adds++;
            if (stored.putIfAbsent(prediction.matchId(), prediction) != null) {
                throw new IllegalStateException("duplicate key " + prediction.matchId());
            }
        }

        @Override
        public Optional<Prediction> findById(String matchId) {
            return Optional.ofNullable(stored.get(matchId));
        }

        @Override
        public List<Prediction> findAll(Collection<String> matchIds) {
            throw new UnsupportedOperationException();
        }
    }

    private static final class InMemoryRatings implements RatingRepository {

        final Map<String, TeamRating> stored = new HashMap<>();
        final List<RatingUpdate> updates = new ArrayList<>();
        final List<String> averageQueries = new ArrayList<>();

        @Override
        public Optional<TeamRating> findForUpdate(String teamId) {
            return Optional.ofNullable(stored.get(teamId));
        }

        @Override
        public void save(TeamRating rating) {
            stored.put(rating.teamId(), rating);
        }

        @Override
        public boolean isApplied(String matchId) {
            return updates.stream().anyMatch(update -> update.matchId().equals(matchId));
        }

        @Override
        public void add(RatingUpdate update) {
            if (isApplied(update.matchId())) {
                throw new IllegalStateException("duplicate key " + update.matchId());
            }
            updates.add(update);
        }

        @Override
        public OptionalDouble averageTotalPoints(String leagueId, int lastMatches) {
            averageQueries.add(leagueId);
            return updates.stream()
                    .filter(update -> update.leagueId().equals(leagueId))
                    .sorted(Comparator.comparing(RatingUpdate::finishedAt).reversed())
                    .limit(lastMatches)
                    .mapToInt(update -> update.homeScore() + update.awayScore())
                    .average();
        }

        @Override
        public List<TeamRating> findTop(Sport sport, int limit) {
            throw new UnsupportedOperationException();
        }
    }
}
