package com.nextresultai.prediction.application;

import static com.nextresultai.prediction.TestMatchEvents.KICKOFF;
import static com.nextresultai.prediction.TestMatchEvents.finished;
import static com.nextresultai.prediction.TestMatchEvents.live;
import static com.nextresultai.prediction.TestMatchEvents.scheduled;
import static org.assertj.core.api.Assertions.assertThat;

import com.nextresultai.events.MatchEventType;
import com.nextresultai.events.Sport;
import com.nextresultai.prediction.application.port.PredictionSnapshotRepository;
import com.nextresultai.prediction.domain.Prediction;
import com.nextresultai.prediction.domain.PredictionSnapshot;
import com.nextresultai.prediction.domain.TeamRating;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

class TrackLivePredictionTest {

    private static final Prediction PRE_MATCH = Prediction.create("sim:1", Sport.FOOTBALL,
            TeamRating.initial("sim:42", Sport.FOOTBALL, "Arsenal"),
            TeamRating.initial("sim:49", Sport.FOOTBALL, "Chelsea"),
            OptionalDouble.empty(), KICKOFF.minusSeconds(3600));

    private final InMemorySnapshots snapshots = new InMemorySnapshots();
    private final List<PredictionSnapshot> published = new ArrayList<>();
    private final TrackLivePrediction useCase = new TrackLivePrediction(snapshots, published::add);

    @Test
    void storesAndPublishesOnlyWhatChangedEnough() {
        useCase.update(PRE_MATCH, scheduled("sim:1"));
        useCase.update(PRE_MATCH, live(MatchEventType.MATCH_STARTED, "sim:1", 0, 0, 1));
        useCase.update(PRE_MATCH, live(MatchEventType.CLOCK_UPDATED, "sim:1", 0, 0, 2));
        useCase.update(PRE_MATCH, live(MatchEventType.CLOCK_UPDATED, "sim:1", 0, 0, 40));
        useCase.update(PRE_MATCH, live(MatchEventType.SCORE_CHANGED, "sim:1", 0, 1, 41));
        useCase.update(PRE_MATCH, finished("sim:1", 0, 1));

        assertThat(snapshots.stored).extracting(PredictionSnapshot::trigger).containsExactly(
                MatchEventType.MATCH_STARTED, MatchEventType.CLOCK_UPDATED,
                MatchEventType.SCORE_CHANGED, MatchEventType.MATCH_FINISHED);
        assertThat(snapshots.stored.getLast().forecast().awayWin()).isEqualTo(1);
        assertThat(published).isEqualTo(snapshots.stored);
    }

    @Test
    void smallStepsOfTheClockAddUp() {
        for (int minute = 1; minute <= 90; minute++) {
            useCase.update(PRE_MATCH,
                    live(MatchEventType.CLOCK_UPDATED, "sim:1", 0, 0, minute));
        }

        // The draw goes from 26 % to about 90 %, which are at most 32 steps of 2 points.
        assertThat(snapshots.stored).hasSizeBetween(10, 33);
    }

    private static final class InMemorySnapshots implements PredictionSnapshotRepository {

        final List<PredictionSnapshot> stored = new ArrayList<>();

        @Override
        public void add(PredictionSnapshot snapshot) {
            stored.add(snapshot);
        }

        @Override
        public Optional<PredictionSnapshot> findLatest(String matchId) {
            return stored.isEmpty() ? Optional.empty() : Optional.of(stored.getLast());
        }

        @Override
        public List<PredictionSnapshot> findLatestOfEach(Collection<String> matchIds) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<PredictionSnapshot> findTimeline(String matchId) {
            return stored;
        }
    }
}
