package com.nextresultai.ingestion.application;

import static com.nextresultai.ingestion.TestMatches.ID;
import static com.nextresultai.ingestion.TestMatches.finished;
import static com.nextresultai.ingestion.TestMatches.live;
import static com.nextresultai.ingestion.TestMatches.scheduled;
import static com.nextresultai.ingestion.TestMatches.withId;
import static com.nextresultai.ingestion.TestMatches.withoutScore;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nextresultai.events.MatchEventType;
import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.events.MatchStatus;
import com.nextresultai.ingestion.application.port.EventPublishingException;
import com.nextresultai.ingestion.application.port.SportsDataProvider;
import com.nextresultai.ingestion.domain.MatchChangeDetector;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class CatchUpMatchesTest {

    private static final Instant NOW = Instant.parse("2026-12-19T20:00:00Z");
    private static final Duration WINDOW = Duration.ofHours(12);

    private final SportsDataProvider provider = mock(SportsDataProvider.class);
    private final InMemoryMatchStateStore store = new InMemoryMatchStateStore();
    private final RecordingPublisher publisher = new RecordingPublisher();
    private final CatchUpMatches catchUp = new CatchUpMatches(provider, store, publisher,
            new MatchChangeDetector(), Clock.fixed(NOW, ZoneOffset.UTC), WINDOW);

    @Test
    void publishesMissedMatchOnce() {
        store.saveSnapshot(scheduled());
        providerReturns(finished(2, 1));

        catchUp.run();
        catchUp.run();

        assertThat(publisher.types()).containsExactly(MatchEventType.MATCH_STARTED,
                MatchEventType.SCORE_CHANGED, MatchEventType.MATCH_FINISHED);
        assertThat(publisher.events)
                .allSatisfy(event -> assertThat(event.match()).isEqualTo(finished(2, 1)));
        assertThat(store.snapshots).containsEntry(ID, finished(2, 1));
    }

    @Test
    void publishesResultOfMatchThatWasNeverSeen() {
        providerReturns(finished(2, 1));

        catchUp.run();

        assertThat(publisher.types()).containsExactly(MatchEventType.MATCH_FINISHED);
    }

    @Test
    void publishesMissedCancellation() {
        store.saveSnapshot(scheduled());
        providerReturns(withoutScore(MatchStatus.CANCELLED));

        catchUp.run();

        assertThat(publisher.types()).containsExactly(MatchEventType.MATCH_CANCELLED);
    }

    @Test
    void publishesNothingForMatchesThatDidNotChange() {
        store.saveSnapshot(finished(2, 1));
        store.saveSnapshot(withId("sim:8", scheduled()));
        providerReturns(finished(2, 1), withId("sim:8", scheduled()));

        catchUp.run();

        assertThat(publisher.events).isEmpty();
    }

    @Test
    void leavesMatchesInPlayToTheLivePoll() {
        store.saveSnapshot(scheduled());
        providerReturns(live(1, 0, "20'"));

        catchUp.run();

        assertThat(publisher.events).isEmpty();
        assertThat(store.snapshots).containsEntry(ID, scheduled());
    }

    @Test
    void neverUndoesAStart() {
        store.saveSnapshot(live(1, 0, "20'"));
        store.saveSnapshot(withId("sim:8", finished(1, 0)));
        providerReturns(scheduled(), withId("sim:8", scheduled()));

        catchUp.run();

        assertThat(publisher.events).isEmpty();
        assertThat(store.snapshots).containsEntry(ID, live(1, 0, "20'"));
    }

    @Test
    void repeatsEverythingAfterFailedPublishing() {
        store.saveSnapshot(scheduled());
        providerReturns(finished(0, 0));
        publisher.failFor = ID;

        assertThatThrownBy(catchUp::run).isInstanceOf(EventPublishingException.class);
        assertThat(store.snapshots).containsEntry(ID, scheduled());

        publisher.failFor = null;
        catchUp.run();
        assertThat(publisher.types()).containsExactly(
                MatchEventType.MATCH_STARTED, MatchEventType.MATCH_FINISHED);
    }

    @Test
    void findsMatchThatWasPlayedInAnOutageLongerThanTheWindow() {
        Instant lastCatchUp = NOW.minus(Duration.ofHours(40));
        store.caughtUpUntil = lastCatchUp;
        // Its stored state has expired, so only the provider still knows it.
        when(provider.fetchMatches(lastCatchUp, lastCatchUp.plus(WINDOW)))
                .thenReturn(List.of(finished(2, 1)));

        catchUp.run();

        assertThat(publisher.types()).containsExactly(MatchEventType.MATCH_FINISHED);
        assertThat(store.caughtUpUntil).isEqualTo(NOW);
    }

    @Test
    void coversTheWholeOutageInStepsWithoutGaps() {
        Instant lastCatchUp = NOW.minus(Duration.ofHours(30));
        store.caughtUpUntil = lastCatchUp;

        catchUp.run();

        // Starts one window earlier, because matches in play were skipped by the last catch-up.
        var steps = inOrder(provider);
        steps.verify(provider).fetchMatches(lastCatchUp.minus(WINDOW), lastCatchUp);
        steps.verify(provider).fetchMatches(lastCatchUp, NOW.minus(Duration.ofHours(18)));
        steps.verify(provider).fetchMatches(
                NOW.minus(Duration.ofHours(18)), NOW.minus(Duration.ofHours(6)));
        steps.verify(provider).fetchMatches(NOW.minus(Duration.ofHours(6)), NOW);
        steps.verifyNoMoreInteractions();
    }

    @Test
    void remembersOnlyTheStepsBeforeAFailedOne() {
        Instant lastCatchUp = NOW.minus(Duration.ofHours(12));
        store.caughtUpUntil = lastCatchUp;
        when(provider.fetchMatches(lastCatchUp, NOW)).thenReturn(List.of(finished(2, 1)));
        publisher.failFor = ID;

        assertThatThrownBy(catchUp::run).isInstanceOf(EventPublishingException.class);

        assertThat(store.caughtUpUntil).isEqualTo(lastCatchUp);
    }

    @Test
    void ignoresAnEndInTheFuture() {
        store.caughtUpUntil = NOW.plus(Duration.ofDays(3));

        catchUp.run();

        verify(provider).fetchMatches(NOW.minus(WINDOW), NOW);
        assertThat(store.caughtUpUntil).isEqualTo(NOW);
    }

    private void providerReturns(MatchSnapshot... matches) {
        when(provider.fetchMatches(NOW.minus(WINDOW), NOW)).thenReturn(List.of(matches));
    }
}
