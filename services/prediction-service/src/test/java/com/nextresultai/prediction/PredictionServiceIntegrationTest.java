package com.nextresultai.prediction;

import static com.nextresultai.prediction.TestMatchEvents.basketballFinished;
import static com.nextresultai.prediction.TestMatchEvents.finished;
import static com.nextresultai.prediction.TestMatchEvents.live;
import static com.nextresultai.prediction.TestMatchEvents.scheduled;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nextresultai.events.EventJson;
import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.MatchEventType;
import com.nextresultai.events.PredictionEvent;
import com.nextresultai.events.Topics;
import com.nextresultai.prediction.application.ProcessMatchEvent;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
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
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Runs the real application against Kafka and PostgreSQL.
 *
 * <p>{@code @Testcontainers} comes first, so its containers stop after the context is closed.
 * Otherwise the Kafka clients would wait for a stopped broker when the JVM exits.
 */
@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext
class PredictionServiceIntegrationTest {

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
    private ConsumerFactory<String, String> consumers;

    @MockitoSpyBean
    private ProcessMatchEvent processMatchEvent;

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
        jdbc.execute("TRUNCATE team_ratings, rating_updates, prediction_snapshots, predictions");
    }

    @Test
    void learnsFromAFinishedMatchAndPredictsTheNextOneWithTheNewRatings() throws Exception {
        publish(Topics.FIXTURE_EVENTS, scheduled("sim:1"));
        MatchEvent result = finished("sim:1", 3, 0);
        publish(Topics.MATCH_EVENTS, result);
        // Delivered twice, for example after a restart of the ingestion service.
        publish(Topics.MATCH_EVENTS, result);
        waitUntilAllOffsetsAreCommitted();

        double arsenal = rating("sim:42");
        double chelsea = rating("sim:49");
        assertThat(arsenal).isGreaterThan(1500);
        assertThat(arsenal + chelsea).isCloseTo(3000, within(1e-9));
        assertThat(count("rating_updates")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT matches_played FROM team_ratings WHERE team_id = ?",
                Integer.class, "sim:42")).isEqualTo(1);

        publish(Topics.FIXTURE_EVENTS, scheduled("sim:2"));
        waitUntilAllOffsetsAreCommitted();

        double firstHomeWin = homeWin("sim:1");
        mvc.perform(get("/api/predictions/sim:2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sport").value("FOOTBALL"))
                .andExpect(jsonPath("$.ratings.home").value(arsenal))
                .andExpect(jsonPath("$.ratings.away").value(chelsea))
                .andExpect(jsonPath("$.modelVersion").value("elo-poisson-v1"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
        assertThat(homeWin("sim:2")).isGreaterThan(firstHomeWin);

        mvc.perform(get("/api/ratings").param("sport", "FOOTBALL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].teamId").value("sim:42"))
                .andExpect(jsonPath("$[0].name").value("Arsenal"))
                .andExpect(jsonPath("$[1].teamId").value("sim:49"));
        mvc.perform(get("/api/predictions/sim:404")).andExpect(status().isNotFound());
    }

    @Test
    void tracksTheLivePredictionFromTheStartToTheFinish() throws Exception {
        String id = "sim:7";
        MatchEvent goal = live(MatchEventType.SCORE_CHANGED, id, 1, 0, 30);
        publish(Topics.MATCH_EVENTS, live(MatchEventType.MATCH_STARTED, id, 0, 0, 1));
        // One minute moves no probability by 2 percentage points.
        publish(Topics.MATCH_EVENTS, live(MatchEventType.CLOCK_UPDATED, id, 0, 0, 2));
        publish(Topics.MATCH_EVENTS, goal);
        publish(Topics.MATCH_EVENTS, goal);
        publish(Topics.MATCH_EVENTS, finished(id, 1, 0));
        waitUntilAllOffsetsAreCommitted();

        String timeline = mvc.perform(get("/api/predictions/" + id + "/timeline"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].trigger").value(
                        contains("MATCH_STARTED", "SCORE_CHANGED", "MATCH_FINISHED")))
                .andExpect(jsonPath("$[2].probabilities.homeWin").value(1.0))
                .andReturn().getResponse().getContentAsString();
        List<Double> homeWins = JsonPath.read(timeline, "$[*].probabilities.homeWin");
        assertThat(homeWins).isSorted().doesNotHaveDuplicates();
        assertThat(homeWins.getFirst()).isCloseTo(homeWin(id), within(0.02));
        mvc.perform(get("/api/predictions/" + id))
                .andExpect(jsonPath("$.live.trigger").value("MATCH_FINISHED"))
                .andExpect(jsonPath("$.live.mostLikelyScore.home").value(1));

        List<PredictionEvent> events = messages(Topics.PREDICTION_EVENTS, id).stream()
                .map(message -> EventJson.predictionFromJson(message.value()))
                .toList();
        assertThat(events).extracting(PredictionEvent::trigger).containsExactly(
                MatchEventType.MATCH_STARTED, MatchEventType.SCORE_CHANGED,
                MatchEventType.MATCH_FINISHED);
        assertThat(events).extracting(PredictionEvent::homeWin)
                .containsExactlyElementsOf(homeWins);
    }

    @Test
    void returnsTheLatestPredictionsOfSeveralMatches() throws Exception {
        publish(Topics.FIXTURE_EVENTS, scheduled("sim:8"));
        publish(Topics.MATCH_EVENTS, live(MatchEventType.MATCH_STARTED, "sim:9", 0, 0, 1));
        publish(Topics.MATCH_EVENTS, live(MatchEventType.SCORE_CHANGED, "sim:9", 1, 0, 30));
        publish(Topics.MATCH_EVENTS, live(MatchEventType.MATCH_STARTED, "sim:10", 0, 0, 1));
        waitUntilAllOffsetsAreCommitted();

        mvc.perform(get("/api/predictions").param("matchIds", "sim:8,sim:9,sim:404"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].matchId").value(contains("sim:8", "sim:9")))
                .andExpect(jsonPath("$[0].occurredAt").value(nullValue()))
                .andExpect(jsonPath("$[0].probabilities.homeWin").value(homeWin("sim:8")))
                .andExpect(jsonPath("$[1].occurredAt").isNotEmpty())
                .andExpect(jsonPath("$[1].expectedScore.home").value(greaterThan(1.0)));
    }

    @Test
    void filtersTheRatingsBySport() throws Exception {
        publish(Topics.MATCH_EVENTS, finished("sim:5", 2, 0));
        publish(Topics.MATCH_EVENTS, basketballFinished("sim:6", 110, 98));
        waitUntilAllOffsetsAreCommitted();

        mvc.perform(get("/api/ratings").param("sport", "FOOTBALL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].teamId").value(contains("sim:42", "sim:49")))
                .andExpect(jsonPath("$[*].sport").value(everyItem(is("FOOTBALL"))));
        mvc.perform(get("/api/ratings").param("sport", "BASKETBALL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].teamId").value(contains("sim:1", "sim:2")))
                .andExpect(jsonPath("$[*].sport").value(everyItem(is("BASKETBALL"))));
        mvc.perform(get("/api/ratings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));
    }

    @Test
    void movesUnreadableEventsToTheDeadLetterTopicAndGoesOn() {
        String id = "sim:3";
        kafka.send(Topics.MATCH_EVENTS, id, "not json").join();
        publish(Topics.MATCH_EVENTS, finished(id, 1, 1));
        waitUntilAllOffsetsAreCommitted();

        assertThat(count("rating_updates")).isEqualTo(1);
        List<ConsumerRecord<String, String>> deadLetters =
                messages(Topics.deadLetter(Topics.MATCH_EVENTS), id);
        assertThat(deadLetters).extracting(ConsumerRecord::value).containsExactly("not json");
        assertThat(header(deadLetters.getFirst(), KafkaHeaders.DLT_ORIGINAL_CONSUMER_GROUP))
                .isEqualTo("prediction-service");
    }

    @Test
    void commitsTheOffsetOnlyAfterTheTransactionSucceeded() {
        List<Integer> updatesBeforeEachAttempt = new CopyOnWriteArrayList<>();
        doAnswer(invocation -> {
            updatesBeforeEachAttempt.add(count("rating_updates"));
            invocation.callRealMethod();
            if (updatesBeforeEachAttempt.size() == 1) {
                throw new IllegalStateException("simulated failure after the rows were written");
            }
            return null;
        }).when(processMatchEvent).apply(any());

        publish(Topics.MATCH_EVENTS, finished("sim:4", 2, 1));
        waitUntilAllOffsetsAreCommitted();

        // The second attempt sees nothing of the first, so the ratings change only once.
        assertThat(updatesBeforeEachAttempt).containsExactly(0, 0);
        assertThat(count("rating_updates")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT matches_played FROM team_ratings WHERE team_id = ?",
                Integer.class, "sim:42")).isEqualTo(1);
    }

    private double homeWin(String matchId) throws Exception {
        String body = mvc.perform(get("/api/predictions/" + matchId))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.<Double>read(body, "$.probabilities.homeWin");
    }

    private double rating(String teamId) {
        return jdbc.queryForObject(
                "SELECT rating FROM team_ratings WHERE team_id = ?", Double.class, teamId);
    }

    private void publish(String topic, MatchEvent event) {
        kafka.send(topic, event.match().matchId(), EventJson.toJson(event)).join();
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    private static void waitUntilAllOffsetsAreCommitted() {
        await().atMost(Duration.ofSeconds(30)).until(() -> uncommittedOffsets() == 0);
    }

    private static String header(ConsumerRecord<?, ?> message, String name) {
        return new String(message.headers().lastHeader(name).value(), StandardCharsets.UTF_8);
    }

    /** Reads a topic from the start, only messages with the key. */
    private List<ConsumerRecord<String, String>> messages(String topic, String key) {
        try (Consumer<String, String> consumer = consumers.createConsumer("test-reader", "")) {
            List<TopicPartition> partitions = consumer.partitionsFor(topic).stream()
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
        long committed = admin.listConsumerGroupOffsets("prediction-service")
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
