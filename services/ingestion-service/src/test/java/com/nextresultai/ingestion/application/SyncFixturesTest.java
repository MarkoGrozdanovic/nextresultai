package com.nextresultai.ingestion.application;

import static com.nextresultai.ingestion.TestMatches.ID;
import static com.nextresultai.ingestion.TestMatches.KICKOFF;
import static com.nextresultai.ingestion.TestMatches.finished;
import static com.nextresultai.ingestion.TestMatches.live;
import static com.nextresultai.ingestion.TestMatches.scheduled;
import static com.nextresultai.ingestion.TestMatches.scheduledAt;
import static com.nextresultai.ingestion.TestMatches.withId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.nextresultai.events.MatchEventType;
import com.nextresultai.ingestion.application.port.SportsDataProvider;
import com.nextresultai.ingestion.domain.MatchChangeDetector;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class SyncFixturesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 19);
    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-12-19T10:00:00Z"), ZoneOffset.UTC);

    private final SportsDataProvider provider = mock(SportsDataProvider.class);
    private final InMemoryMatchStateStore store = new InMemoryMatchStateStore();
    private final RecordingPublisher publisher = new RecordingPublisher();
    private final SyncFixtures sync = new SyncFixtures(
            provider, store, publisher, new MatchChangeDetector(), CLOCK, 1);

    @Test
    void publishesNewFixturesOnce() {
        when(provider.fetchFixtures(TODAY)).thenReturn(List.of(scheduled()));

        sync.run();
        sync.run();

        assertThat(publisher.types()).containsExactly(MatchEventType.MATCH_SCHEDULED);
        assertThat(store.snapshots).containsEntry(ID, scheduled());
    }

    @Test
    void publishesMovedKickoff() {
        store.saveSnapshot(scheduled());
        when(provider.fetchFixtures(TODAY))
                .thenReturn(List.of(scheduledAt(KICKOFF.plusSeconds(3600))));

        sync.run();

        assertThat(publisher.types()).containsExactly(MatchEventType.MATCH_RESCHEDULED);
    }

    @Test
    void fetchesTodayAndDaysAhead() {
        sync.run();

        verify(provider).fetchFixtures(TODAY);
        verify(provider).fetchFixtures(TODAY.plusDays(1));
        verifyNoMoreInteractions(provider);
    }

    @Test
    void leavesStartedMatchesToTheLivePoll() {
        store.saveSnapshot(live(1, 0, "20'"));
        when(provider.fetchFixtures(TODAY)).thenReturn(List.of(
                scheduled(),
                withId("sim:8", live(0, 0, "5'")),
                withId("sim:9", finished(2, 2))));

        sync.run();

        assertThat(publisher.events).isEmpty();
        assertThat(store.snapshots).containsOnlyKeys(ID).containsValue(live(1, 0, "20'"));
    }

    @Test
    void failedDayDoesNotStopTheNextDay() {
        when(provider.fetchFixtures(TODAY)).thenThrow(new IllegalStateException("down"));
        when(provider.fetchFixtures(TODAY.plusDays(1))).thenReturn(List.of(scheduled()));

        sync.run();

        assertThat(publisher.types()).containsExactly(MatchEventType.MATCH_SCHEDULED);
    }

    @Test
    void doesNotSaveFixturesThatWereNotPublished() {
        publisher.failFor = ID;
        when(provider.fetchFixtures(TODAY)).thenReturn(List.of(scheduled()));

        sync.run();

        assertThat(store.snapshots).isEmpty();
    }
}
