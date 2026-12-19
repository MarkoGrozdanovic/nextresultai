package com.nextresultai.ingestion.application;

import static com.nextresultai.ingestion.TestMatches.ID;
import static com.nextresultai.ingestion.TestMatches.finished;
import static com.nextresultai.ingestion.TestMatches.live;
import static com.nextresultai.ingestion.TestMatches.withId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.nextresultai.events.MatchEventType;
import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.ingestion.application.port.SportsDataProvider;
import com.nextresultai.ingestion.domain.MatchChangeDetector;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PollLiveMatchesTest {

    private final SportsDataProvider provider = mock(SportsDataProvider.class);
    private final InMemoryMatchStateStore store = new InMemoryMatchStateStore();
    private final RecordingPublisher publisher = new RecordingPublisher();
    private final PollLiveMatches poll = new PollLiveMatches(
            provider, store, publisher, new MatchChangeDetector(), Clock.systemUTC());

    @Test
    void publishesNewLiveMatchAndRemembersIt() {
        MatchSnapshot match = live(0, 0, "1'");
        pollWith(match);

        assertThat(publisher.types()).containsExactly(MatchEventType.MATCH_STARTED);
        assertThat(store.snapshots).containsEntry(ID, match);
        assertThat(store.liveMatchIds).containsExactly(ID);
    }

    @Test
    void publishesNothingWhenNothingChanged() {
        pollWith(live(0, 0, "1'"));
        publisher.events.clear();

        pollWith(live(0, 0, "1'"));

        assertThat(publisher.events).isEmpty();
    }

    @Test
    void finishesMatchThatLeftTheLiveList() {
        pollWith(live(1, 0, "90'"));
        publisher.events.clear();
        when(provider.fetchMatch(ID)).thenReturn(Optional.of(finished(1, 0)));

        pollWith();

        assertThat(publisher.types()).containsExactly(MatchEventType.MATCH_FINISHED);
        assertThat(store.snapshots).containsEntry(ID, finished(1, 0));
        assertThat(store.liveMatchIds).isEmpty();
    }

    @Test
    void keepsMatchThatIsMissingFromTheListButStillInPlay() {
        pollWith(live(1, 0, "80'"));
        when(provider.fetchMatch(ID)).thenReturn(Optional.of(live(1, 0, "81'")));

        pollWith();

        assertThat(store.liveMatchIds).containsExactly(ID);
        assertThat(publisher.types()).doesNotContain(MatchEventType.MATCH_FINISHED);
    }

    @Test
    void keepsTryingWhenTheFinalStateIsUnknown() {
        pollWith(live(1, 0, "90'"));
        publisher.events.clear();
        when(provider.fetchMatch(ID))
                .thenReturn(Optional.empty())
                .thenThrow(new IllegalStateException("provider is down"))
                .thenReturn(Optional.of(finished(1, 0)));

        pollWith();
        pollWith();
        assertThat(publisher.events).isEmpty();
        assertThat(store.liveMatchIds).containsExactly(ID);

        pollWith();
        assertThat(publisher.types()).containsExactly(MatchEventType.MATCH_FINISHED);
    }

    @Test
    void givesUpOnUnknownMatchWhenItsStateExpired() {
        store.liveMatchIds.add(ID);
        when(provider.fetchMatch(ID)).thenReturn(Optional.empty());

        pollWith();

        assertThat(store.liveMatchIds).isEmpty();
        assertThat(publisher.events).isEmpty();
    }

    @Test
    void repeatsChangeAfterFailedPublishing() {
        pollWith(live(0, 0, "10'"));
        publisher.events.clear();

        publisher.failFor = ID;
        pollWith(live(1, 0, "11'"));
        assertThat(store.snapshots).containsEntry(ID, live(0, 0, "10'"));

        publisher.failFor = null;
        pollWith(live(1, 0, "12'"));
        assertThat(publisher.types()).containsExactly(MatchEventType.SCORE_CHANGED);
    }

    @Test
    void failureOfOneMatchDoesNotAffectOthers() {
        publisher.failFor = ID;

        pollWith(live(0, 0, "1'"), withId("sim:8", live(0, 0, "1'")));

        assertThat(publisher.events).singleElement()
                .satisfies(event -> assertThat(event.match().matchId()).isEqualTo("sim:8"));
    }

    private void pollWith(MatchSnapshot... liveMatches) {
        when(provider.fetchLiveMatches()).thenReturn(List.of(liveMatches));
        poll.run();
    }
}
