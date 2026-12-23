package com.nextresultai.ingestion.adapter.scheduling;

import com.nextresultai.ingestion.application.CatchUpMatches;
import com.nextresultai.ingestion.application.PollLiveMatches;
import com.nextresultai.ingestion.application.SyncFixtures;
import com.nextresultai.ingestion.config.IngestionProperties;
import java.time.Duration;
import java.time.ZoneOffset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.FixedDelayTask;
import org.springframework.scheduling.config.OneTimeTask;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.scheduling.support.CronTrigger;

/**
 * Runs the use cases regularly.
 *
 * <p>All jobs share the single scheduler thread that Spring Boot creates by default, so two jobs
 * never change the same match at the same time. Do not increase
 * {@code spring.task.scheduling.pool.size}.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnBooleanProperty("nextresultai.ingestion.scheduling-enabled")
class IngestionScheduler implements SchedulingConfigurer {

    private static final Logger log = LoggerFactory.getLogger(IngestionScheduler.class);

    private final PollLiveMatches pollLiveMatches;
    private final SyncFixtures syncFixtures;
    private final CatchUpMatches catchUpMatches;
    private final IngestionProperties properties;

    IngestionScheduler(PollLiveMatches pollLiveMatches, SyncFixtures syncFixtures,
            CatchUpMatches catchUpMatches, IngestionProperties properties) {
        this.pollLiveMatches = pollLiveMatches;
        this.syncFixtures = syncFixtures;
        this.catchUpMatches = catchUpMatches;
        this.properties = properties;
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        Duration interval = properties.livePoll().interval();
        String cron = properties.fixtureSync().cron();

        registrar.scheduleOneTimeTask(new OneTimeTask(this::syncFixtures, Duration.ZERO));
        registrar.scheduleCronTask(
                new CronTask(this::syncFixtures, new CronTrigger(cron, ZoneOffset.UTC)));
        registrar.scheduleFixedDelayTask(new FixedDelayTask(
                this::catchUpMatches, properties.catchUp().interval(), Duration.ZERO));
        registrar.scheduleFixedDelayTask(
                new FixedDelayTask(this::pollLiveMatches, interval, interval));
    }

    void pollLiveMatches() {
        runSafely("Live poll", pollLiveMatches::run);
    }

    void syncFixtures() {
        runSafely("Fixture sync", syncFixtures::run);
    }

    void catchUpMatches() {
        runSafely("Catch-up", catchUpMatches::run);
    }

    /** Logs a failure instead of passing it on, so that it never stops the next run. */
    private static void runSafely(String job, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            log.error("{} failed, trying again at the next run", job, e);
        }
    }
}
