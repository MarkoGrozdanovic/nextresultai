package com.nextresultai.match;

import static com.nextresultai.match.TestMatchEvents.KICKOFF;
import static com.nextresultai.match.TestMatchEvents.event;
import static com.nextresultai.match.TestMatchEvents.finished;
import static com.nextresultai.match.TestMatchEvents.live;
import static com.nextresultai.match.TestMatchEvents.scheduled;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nextresultai.events.EventJson;
import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.MatchEventType;
import com.nextresultai.events.Sport;
import com.nextresultai.events.Topics;
import com.nextresultai.match.application.ApplyMatchEvent;
import com.nextresultai.match.application.port.MatchQueries;
import com.nextresultai.match.domain.Match;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Runs the real application against Kafka, PostgreSQL and Redis. */
@SpringBootTest(properties = "spring.datasource.hikari.connection-timeout=1000")
@AutoConfigureMockMvc
@Testcontainers
class MatchServiceIntegrationTest {

    // The same images as in docker-compose.yml.
    @Container
    @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.4.0")
            .withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "false");

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.12-alpine");

    @Container
    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:8.12.2-alpine").withExposedPorts(6379);

    private static final int PARTITIONS = 2;

    private static Admin admin;

    @Autowired
    private KafkaTemplate<String, String> kafka;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private MatchQueries queries;

    @Autowired
    private StringRedisTemplate redis;

    @Autowired
    private ConsumerFactory<String, String> consumers;

    @MockitoBean
    private Clock clock;

    @MockitoSpyBean
    private ApplyMatchEvent applyMatchEvent;

    @BeforeAll
    static void openAdmin() {
        admin = Admin.create(Map.<String, Object>of(
                AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers()));
    }

    @AfterAll
    static void closeAdmin() {
        admin.close();
    }

    @BeforeEach
    void reset() {
        waitUntilAllOffsetsAreCommitted();
        jdbc.execute("TRUNCATE matches, teams, leagues");
        redis.delete(redis.keys("match:*"));
        when(clock.instant()).thenReturn(KICKOFF);
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
    }

    @Test
    void storesTheLifeOfAMatch() {
        String id = "sim:1";
        MatchEvent announced = event(
                MatchEventType.MATCH_SCHEDULED, KICKOFF.minusSeconds(3600), scheduled(id));
        MatchEvent goal = event(
                MatchEventType.SCORE_CHANGED, KICKOFF.plusSeconds(60), live(id, 1, 0, "2'"));

        publish(Topics.FIXTURE_EVENTS, announced);
        waitUntilAllOffsetsAreCommitted();
        assertThat(row(id)).containsEntry("status", "SCHEDULED").containsEntry("home_score", null);

        publish(Topics.MATCH_EVENTS, goal);
        waitUntilAllOffsetsAreCommitted();
        assertThat(row(id)).containsEntry("status", "LIVE").containsEntry("clock", "2'");

        publish(Topics.MATCH_EVENTS, event(
                MatchEventType.MATCH_FINISHED, KICKOFF.plusSeconds(5400), finished(id, 2, 1)));
        // A repeated event and an older one from the other topic.
        publish(Topics.MATCH_EVENTS, goal);
        publish(Topics.FIXTURE_EVENTS, announced);
        waitUntilAllOffsetsAreCommitted();

        assertThat(row(id))
                .containsEntry("status", "FINISHED")
                .containsEntry("home_score", 2)
                .containsEntry("away_score", 1)
                .containsEntry("clock", null)
                .containsEntry("league_id", "sim:39")
                .containsEntry("home_team_id", "sim:42")
                .containsEntry("away_team_id", "sim:49");
        assertThat(count("matches")).isEqualTo(1);
        assertThat(count("leagues")).isEqualTo(1);
        assertThat(count("teams")).isEqualTo(2);
    }

    @Test
    void movesUnreadableAndInvalidEventsToTheDeadLetterTopics() {
        String id = "sim:2";
        MatchEvent started = event(MatchEventType.MATCH_STARTED, KICKOFF, live(id, 1, 0, "1'"));
        String valid = EventJson.toJson(started);
        String negativeScore = valid.replace("\"homeScore\":1", "\"homeScore\":-1");
        // The event is valid and newer, but PostgreSQL cannot store this character.
        String badCharacter = EventJson.toJson(event(
                MatchEventType.SCORE_CHANGED, KICKOFF.plusSeconds(60), live(id, 2, 0, "2'")))
                .replace("Arsenal", "Arsenal\\u0000");
        assertThat(negativeScore).isNotEqualTo(valid);
        assertThat(badCharacter).contains("u0000");

        kafka.send(Topics.MATCH_EVENTS, id, "not json").join();
        kafka.send(Topics.MATCH_EVENTS, id, negativeScore).join();
        publish(Topics.MATCH_EVENTS, started);
        kafka.send(Topics.FIXTURE_EVENTS, id, badCharacter).join();
        waitUntilAllOffsetsAreCommitted();

        assertThat(row(id)).containsEntry("status", "LIVE");
        List<ConsumerRecord<String, String>> deadLetters = deadLetters(id);
        assertThat(deadLetters)
                .extracting(ConsumerRecord::topic, ConsumerRecord::value)
                .containsExactlyInAnyOrder(
                        tuple("match-events.DLT", "not json"),
                        tuple("match-events.DLT", negativeScore),
                        tuple("fixture-events.DLT", badCharacter));
        assertThat(deadLetters).allSatisfy(message -> {
            assertThat(message.topic()).isEqualTo(
                    header(message, KafkaHeaders.DLT_ORIGINAL_TOPIC) + ".DLT");
            assertThat(header(message, KafkaHeaders.DLT_ORIGINAL_CONSUMER_GROUP))
                    .isEqualTo("match-service");
            assertThat(header(message, KafkaHeaders.DLT_EXCEPTION_CAUSE_FQCN)).isNotBlank();
            assertThat(header(message, KafkaHeaders.DLT_EXCEPTION_MESSAGE)).isNotBlank();
        });
    }

    @Test
    void retriesWhileTheDatabaseIsDown() throws Exception {
        String id = "sim:10";
        AtomicBoolean stopped = new AtomicBoolean();
        doAnswer(invocation -> {
            invocation.callRealMethod();
            if (stopped.compareAndSet(false, true)) {
                // The connection breaks before the commit, and new ones are refused.
                stopDatabase();
            }
            return null;
        }).when(applyMatchEvent).apply(any());

        try {
            publish(Topics.MATCH_EVENTS,
                    event(MatchEventType.MATCH_STARTED, KICKOFF, live(id, 0, 0, "1'")));
            await().untilTrue(stopped);
            // A permanent failure would be a dead letter after about 8 seconds.
            await().during(Duration.ofSeconds(12)).atMost(Duration.ofSeconds(15))
                    .until(() -> uncommittedOffsets() == 1);
        } finally {
            startDatabase();
        }
        waitUntilAllOffsetsAreCommitted();

        assertThat(row(id)).containsEntry("status", "LIVE");
        assertThat(deadLetters(id)).isEmpty();
    }

    /** Both failures have the same class, so Spring Kafka does not start a new row of retries. */
    @Test
    void retriesAnOutageThatFollowsAPermanentFailure() {
        String id = "sim:11";
        AtomicInteger attempts = new AtomicInteger();
        doAnswer(invocation -> switch (attempts.incrementAndGet()) {
            case 1, 2, 3 -> throw jpaFailure("22021");
            case 4 -> throw jpaFailure("08006");
            default -> invocation.callRealMethod();
        }).when(applyMatchEvent).apply(any());

        publish(Topics.MATCH_EVENTS,
                event(MatchEventType.MATCH_STARTED, KICKOFF, live(id, 0, 0, "1'")));
        waitUntilAllOffsetsAreCommitted();

        assertThat(row(id)).containsEntry("status", "LIVE");
        assertThat(attempts).hasValue(5);
        assertThat(deadLetters(id)).isEmpty();
    }

    @Test
    void commitsTheOffsetOnlyAfterTheTransactionSucceeded() {
        String id = "sim:3";
        List<Long> uncommittedAtEachAttempt = new CopyOnWriteArrayList<>();
        List<Integer> rowsBeforeEachAttempt = new CopyOnWriteArrayList<>();
        doAnswer(invocation -> {
            uncommittedAtEachAttempt.add(uncommittedOffsets());
            rowsBeforeEachAttempt.add(count("matches"));
            invocation.callRealMethod();
            if (uncommittedAtEachAttempt.size() == 1) {
                throw new IllegalStateException("simulated failure after the row was written");
            }
            return null;
        }).when(applyMatchEvent).apply(any());

        publish(Topics.MATCH_EVENTS,
                event(MatchEventType.MATCH_STARTED, KICKOFF, live(id, 0, 0, "1'")));
        waitUntilAllOffsetsAreCommitted();

        // Second attempt: the offset is still uncommitted and the first row was rolled back.
        assertThat(uncommittedAtEachAttempt).containsExactly(1L, 1L);
        assertThat(rowsBeforeEachAttempt).containsExactly(0, 0);
        assertThat(row(id)).containsEntry("status", "LIVE");
    }

    @Test
    void returnsAStoredMatchOverRest() throws Exception {
        publish(Topics.MATCH_EVENTS, event(
                MatchEventType.MATCH_FINISHED, KICKOFF.plusSeconds(5400), finished("sim:4", 2, 1)));
        waitUntilAllOffsetsAreCommitted();

        mvc.perform(get("/api/matches").param("date", "2026-12-19").param("sport", "FOOTBALL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value("sim:4"))
                .andExpect(jsonPath("$[0].league.id").value("sim:39"))
                .andExpect(jsonPath("$[0].home.name").value("Arsenal"))
                .andExpect(jsonPath("$[0].homeScore").value(2))
                .andExpect(jsonPath("$[0].status").value("FINISHED"));
    }

    @Test
    void queriesFilterByStatusSportAndKickoff() {
        publish(Topics.MATCH_EVENTS,
                event(MatchEventType.MATCH_STARTED, KICKOFF, live("sim:5", 0, 0, "1'")));
        publish(Topics.FIXTURE_EVENTS,
                event(MatchEventType.MATCH_SCHEDULED, KICKOFF, scheduled("sim:6")));
        waitUntilAllOffsetsAreCommitted();

        assertThat(queries.findInPlay(null)).extracting(Match::id).containsExactly("sim:5");
        assertThat(queries.findInPlay(Sport.FOOTBALL)).hasSize(1);
        assertThat(queries.findInPlay(Sport.BASKETBALL)).isEmpty();

        // The start of the period is included, the end is not.
        assertThat(queries.findByKickoffBetween(KICKOFF, KICKOFF.plusSeconds(1), null))
                .extracting(Match::id).containsExactly("sim:5", "sim:6");
        assertThat(queries.findByKickoffBetween(KICKOFF.minusSeconds(1), KICKOFF, null)).isEmpty();
        assertThat(queries.findByKickoffBetween(
                KICKOFF, KICKOFF.plusSeconds(1), Sport.BASKETBALL)).isEmpty();

        assertThat(queries.findById("sim:6")).map(Match::id).contains("sim:6");
        assertThat(queries.findById("sim:404")).isEmpty();
    }

    @Test
    void returnsACachedMatchUntilAnEventEvictsIt() throws Exception {
        String id = "sim:20";
        String key = "match:one:" + id;
        publish(Topics.MATCH_EVENTS,
                event(MatchEventType.MATCH_STARTED, KICKOFF, live(id, 0, 0, "1'")));
        waitUntilAllOffsetsAreCommitted();

        expectHomeScore(id, 0);
        assertThat(redis.getExpire(key, TimeUnit.MILLISECONDS)).isBetween(1L, 3000L);
        // From here on only an eviction can remove the entry, not the passing of time.
        redis.persist(key);
        jdbc.update("UPDATE matches SET home_score = 9 WHERE id = ?", id);
        expectHomeScore(id, 0);

        publish(Topics.MATCH_EVENTS, event(
                MatchEventType.SCORE_CHANGED, KICKOFF.plusSeconds(60), live(id, 1, 0, "2'")));
        waitUntilAllOffsetsAreCommitted();
        assertThat(redis.hasKey(key)).isFalse();
        expectHomeScore(id, 1);
    }

    @Test
    void cachesTheLiveListForAShortTime() throws Exception {
        publish(Topics.MATCH_EVENTS,
                event(MatchEventType.MATCH_STARTED, KICKOFF, live("sim:21", 0, 0, "1'")));
        waitUntilAllOffsetsAreCommitted();

        mvc.perform(get("/api/matches/live")).andExpect(jsonPath("$.length()").value(1));
        assertThat(redis.getExpire("match:live:ALL", TimeUnit.MILLISECONDS)).isBetween(1L, 3000L);
        redis.persist("match:live:ALL");
        jdbc.execute("TRUNCATE matches, teams, leagues");

        mvc.perform(get("/api/matches/live")).andExpect(jsonPath("$.length()").value(1));
        // Each sport has its own entry.
        mvc.perform(get("/api/matches/live").param("sport", "FOOTBALL"))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void aCachedMatchStillBecomesUnknown() throws Exception {
        String id = "sim:22";
        publish(Topics.MATCH_EVENTS,
                event(MatchEventType.MATCH_STARTED, KICKOFF, live(id, 1, 0, "1'")));
        waitUntilAllOffsetsAreCommitted();
        mvc.perform(get("/api/matches/" + id)).andExpect(jsonPath("$.status").value("LIVE"));
        mvc.perform(get("/api/matches/live")).andExpect(jsonPath("$.length()").value(1));
        redis.persist("match:one:" + id);
        redis.persist("match:live:ALL");

        when(clock.instant()).thenReturn(KICKOFF.plus(Duration.ofHours(5)));

        mvc.perform(get("/api/matches/" + id)).andExpect(jsonPath("$.status").value("UNKNOWN"));
        mvc.perform(get("/api/matches/live")).andExpect(jsonPath("$.length()").value(0));
        assertThat(redis.hasKey("match:one:" + id)).isTrue();
        assertThat(redis.hasKey("match:live:ALL")).isTrue();
    }

    @Test
    void evictsOnlyAfterTheCommit() {
        String key = "match:one:sim:23";
        redis.opsForValue().set(key, "cached");
        List<Boolean> cachedAtEachStep = new CopyOnWriteArrayList<>();
        doAnswer(invocation -> {
            cachedAtEachStep.add(redis.hasKey(key));
            invocation.callRealMethod();
            cachedAtEachStep.add(redis.hasKey(key));
            if (cachedAtEachStep.size() == 2) {
                throw new IllegalStateException("simulated failure, so the transaction rolls back");
            }
            return null;
        }).when(applyMatchEvent).apply(any());

        publish(Topics.MATCH_EVENTS,
                event(MatchEventType.MATCH_STARTED, KICKOFF, live("sim:23", 0, 0, "1'")));
        waitUntilAllOffsetsAreCommitted();

        assertThat(cachedAtEachStep).containsExactly(true, true, true, true);
        assertThat(redis.hasKey(key)).isFalse();
    }

    @Test
    void worksWithoutRedis() throws Exception {
        String id = "sim:24";
        REDIS.getDockerClient().pauseContainerCmd(REDIS.getContainerId()).exec();
        try {
            publish(Topics.MATCH_EVENTS,
                    event(MatchEventType.MATCH_STARTED, KICKOFF, live(id, 1, 0, "1'")));
            waitUntilAllOffsetsAreCommitted();

            expectHomeScore(id, 1);
            mvc.perform(get("/api/matches/live")).andExpect(jsonPath("$.length()").value(1));
        } finally {
            REDIS.getDockerClient().unpauseContainerCmd(REDIS.getContainerId()).exec();
        }
        assertThat(deadLetters(id)).isEmpty();
    }

    private void expectHomeScore(String matchId, int score) throws Exception {
        mvc.perform(get("/api/matches/" + matchId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.homeScore").value(score));
    }

    private void publish(String topic, MatchEvent event) {
        kafka.send(topic, event.match().matchId(), EventJson.toJson(event)).join();
    }

    private Map<String, Object> row(String matchId) {
        return jdbc.queryForMap("SELECT * FROM matches WHERE id = ?", matchId);
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    private static void waitUntilAllOffsetsAreCommitted() {
        await().atMost(Duration.ofSeconds(30)).until(() -> uncommittedOffsets() == 0);
    }

    private static JpaSystemException jpaFailure(String sqlState) {
        return new JpaSystemException(
                new RuntimeException(new SQLException("simulated", sqlState)));
    }

    private static void stopDatabase() throws SQLException {
        administrate("ALTER DATABASE " + POSTGRES.getDatabaseName() + " ALLOW_CONNECTIONS false",
                "SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = '"
                        + POSTGRES.getDatabaseName() + "'");
    }

    private static void startDatabase() throws SQLException {
        administrate("ALTER DATABASE " + POSTGRES.getDatabaseName() + " ALLOW_CONNECTIONS true");
    }

    /** Uses another database of the same server, which stays available. */
    private static void administrate(String... commands) throws SQLException {
        String url = "jdbc:postgresql://" + POSTGRES.getHost() + ":"
                + POSTGRES.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT) + "/postgres";
        try (Connection connection = DriverManager.getConnection(
                url, POSTGRES.getUsername(), POSTGRES.getPassword());
                Statement statement = connection.createStatement()) {
            for (String command : commands) {
                statement.execute(command);
            }
        }
    }

    private static String header(ConsumerRecord<?, ?> message, String name) {
        return new String(message.headers().lastHeader(name).value(), StandardCharsets.UTF_8);
    }

    /** Reads both dead-letter topics from the start and returns the messages with the key. */
    private List<ConsumerRecord<String, String>> deadLetters(String key) {
        try (Consumer<String, String> consumer = consumers.createConsumer("dead-letter-test", "")) {
            List<TopicPartition> partitions = Stream.of("match-events.DLT", "fixture-events.DLT")
                    .flatMap(topic -> consumer.partitionsFor(topic).stream())
                    .map(info -> new TopicPartition(info.topic(), info.partition()))
                    .toList();
            consumer.assign(partitions);
            consumer.seekToBeginning(partitions);
            Map<TopicPartition, Long> ends = consumer.endOffsets(partitions);
            List<ConsumerRecord<String, String>> messages = new ArrayList<>();
            while (partitions.stream().anyMatch(
                    partition -> consumer.position(partition) < ends.get(partition))) {
                consumer.poll(Duration.ofMillis(200)).forEach(messages::add);
            }
            return messages.stream().filter(message -> key.equals(message.key())).toList();
        }
    }

    /** Number of messages in both topics that the service has not confirmed yet. */
    private static long uncommittedOffsets() throws Exception {
        Map<TopicPartition, OffsetSpec> ends =
                List.of(Topics.MATCH_EVENTS, Topics.FIXTURE_EVENTS).stream()
                        .flatMap(topic -> IntStream.range(0, PARTITIONS)
                                .mapToObj(number -> new TopicPartition(topic, number)))
                        .collect(Collectors.toMap(
                                partition -> partition, partition -> OffsetSpec.latest()));
        long published = admin.listOffsets(ends).all().get().values().stream()
                .mapToLong(end -> end.offset()).sum();
        // A partition without a commit is missing or null.
        long committed = admin.listConsumerGroupOffsets("match-service")
                .partitionsToOffsetAndMetadata().get().values().stream()
                .mapToLong(offset -> offset == null ? 0 : offset.offset()).sum();
        return published - committed;
    }

    /** In production the ingestion service creates the topics. */
    @TestConfiguration
    static class Topology {

        @Bean
        NewTopic matchEventsTopic() {
            return new NewTopic(Topics.MATCH_EVENTS, PARTITIONS, (short) 1);
        }

        @Bean
        NewTopic fixtureEventsTopic() {
            return new NewTopic(Topics.FIXTURE_EVENTS, PARTITIONS, (short) 1);
        }
    }
}
