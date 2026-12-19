package com.nextresultai.match;

import static com.nextresultai.match.TestMatchEvents.KICKOFF;
import static com.nextresultai.match.TestMatchEvents.event;
import static com.nextresultai.match.TestMatchEvents.finished;
import static com.nextresultai.match.TestMatchEvents.live;
import static com.nextresultai.match.TestMatchEvents.scheduled;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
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
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.admin.OffsetSpec;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Runs the real application against Kafka and PostgreSQL. */
@SpringBootTest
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
    void clearDatabase() {
        waitUntilAllOffsetsAreCommitted();
        jdbc.execute("TRUNCATE matches, teams, leagues");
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
    void skipsAnEventThatCannotBeRead() {
        String id = "sim:2";
        kafka.send(Topics.MATCH_EVENTS, id, "not json").join();
        publish(Topics.MATCH_EVENTS,
                event(MatchEventType.MATCH_STARTED, KICKOFF, live(id, 0, 0, "1'")));
        waitUntilAllOffsetsAreCommitted();

        assertThat(row(id)).containsEntry("status", "LIVE");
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
