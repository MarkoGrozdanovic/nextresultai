package com.nextresultai.ingestion.adapter.scheduling;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import com.nextresultai.ingestion.application.CatchUpMatches;
import com.nextresultai.ingestion.application.PollLiveMatches;
import com.nextresultai.ingestion.application.SyncFixtures;
import com.nextresultai.ingestion.config.IngestionProperties;
import com.nextresultai.ingestion.config.IngestionProperties.CatchUp;
import com.nextresultai.ingestion.config.IngestionProperties.FixtureSync;
import com.nextresultai.ingestion.config.IngestionProperties.LivePoll;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.config.IntervalTask;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;

class IngestionSchedulerTest {

    private final PollLiveMatches poll = mock(PollLiveMatches.class);
    private final SyncFixtures sync = mock(SyncFixtures.class);
    private final CatchUpMatches catchUp = mock(CatchUpMatches.class);
    private final IngestionScheduler scheduler = new IngestionScheduler(poll, sync, catchUp,
            new IngestionProperties(true, new LivePoll(Duration.ofSeconds(5)),
                    new FixtureSync(1, "0 0 3 * * *"),
                    new CatchUp(Duration.ofHours(12), Duration.ofHours(1))));

    @Test
    void failuresDoNotReachTheSchedulerThread() {
        doThrow(new IllegalStateException("provider is down")).when(poll).run();
        doThrow(new IllegalStateException("provider is down")).when(sync).run();
        doThrow(new IllegalStateException("provider is down")).when(catchUp).run();

        assertThatCode(scheduler::pollLiveMatches).doesNotThrowAnyException();
        assertThatCode(scheduler::syncFixtures).doesNotThrowAnyException();
        assertThatCode(scheduler::catchUpMatches).doesNotThrowAnyException();
    }

    @Test
    void usesConfiguredTimes() {
        ScheduledTaskRegistrar registrar = new ScheduledTaskRegistrar();

        scheduler.configureTasks(registrar);

        assertThat(registrar.getFixedDelayTaskList())
                .extracting(IntervalTask::getInitialDelayDuration,
                        IntervalTask::getIntervalDuration)
                .containsExactlyInAnyOrder(
                        tuple(Duration.ZERO, Duration.ofHours(1)),
                        tuple(Duration.ofSeconds(5), Duration.ofSeconds(5)));
        assertThat(registrar.getCronTaskList()).singleElement()
                .satisfies(task -> assertThat(task.getExpression()).isEqualTo("0 0 3 * * *"));
    }
}
