package com.nextresultai.ingestion;

import static com.nextresultai.ingestion.TestMatches.ID;
import static com.nextresultai.ingestion.TestMatches.finished;
import static com.nextresultai.ingestion.TestMatches.live;
import static com.nextresultai.ingestion.TestMatches.scheduled;
import static com.nextresultai.ingestion.TestMatches.withId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.nextresultai.events.EventJson;
import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.MatchEventType;
import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.events.Topics;
import com.nextresultai.ingestion.application.CatchUpMatches;
import com.nextresultai.ingestion.application.PollLiveMatches;
import com.nextresultai.ingestion.application.SyncFixtures;
import com.nextresultai.ingestion.application.port.SportsDataProvider;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

/** Runs the real application against Kafka and Redis. Only the provider is replaced. */
@SpringBootTest(properties = "nextresultai.ingestion.scheduling-enabled=false")
@Testcontainers
class IngestionIntegrationTest {

    // The same images as in docker-compose.yml.
    @Container
    @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.4.0")
            .withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "false");

    @Container
    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:8.12.2-alpine").withExposedPorts(6379);

    @MockitoBean
    private SportsDataProvider provider;

    @Autowired
    private PollLiveMatches pollLiveMatches;

    @Autowired
    private SyncFixtures syncFixtures;

    @Autowired
    private CatchUpMatches catchUpMatches;

    @Autowired
    private StringRedisTemplate redis;

    @BeforeEach
    void clearRedis() {
        redis.delete(redis.keys("ingest:*"));
    }

    @Test
    void publishesTheLifeOfAMatch() {
        when(provider.fetchFixtures(any())).thenReturn(List.of(scheduled()), List.of());
        syncFixtures.run();

        pollWith(live(0, 0, "1'"));
        pollWith(live(0, 0, "1'"));
        pollWith(live(1, 0, "6'"));
        assertThat(redis.opsForSet().members("ingest:live-matches")).containsExactly(ID);
        assertThat(redis.getExpire("ingest:match:" + ID))
                .isBetween(Duration.ofHours(47).toSeconds(), Duration.ofHours(48).toSeconds());

        when(provider.fetchMatch(ID)).thenReturn(Optional.of(finished(1, 0)));
        pollWith();
        assertThat(redis.hasKey("ingest:live-matches")).isFalse();

        assertThat(messagesOf(ID, Topics.FIXTURE_EVENTS, 3))
                .extracting(message -> EventJson.fromJson(message.value()).type())
                .containsExactly(MatchEventType.MATCH_SCHEDULED);

        assertThat(messagesOf(ID, Topics.MATCH_EVENTS, 6))
                .extracting(message -> EventJson.fromJson(message.value()))
                .extracting(MatchEvent::type, MatchEvent::match)
                .containsExactly(
                        tuple(MatchEventType.MATCH_STARTED, live(0, 0, "1'")),
                        tuple(MatchEventType.SCORE_CHANGED, live(1, 0, "6'")),
                        tuple(MatchEventType.MATCH_FINISHED, finished(1, 0)));
    }

    @Test
    void catchesUpOnAMatchThatWasPlayedWhileTheServiceWasOff() {
        String missedId = "sim:8";
        when(provider.fetchFixtures(any()))
                .thenReturn(List.of(withId(missedId, scheduled())), List.of());
        syncFixtures.run();
        MatchSnapshot result = withId(missedId, finished(2, 1));
        when(provider.fetchMatches(any(), any())).thenReturn(List.of(result));

        catchUpMatches.run();
        catchUpMatches.run();

        assertThat(messagesOf(missedId, Topics.MATCH_EVENTS, 6))
                .extracting(message -> EventJson.fromJson(message.value()))
                .extracting(MatchEvent::type, MatchEvent::match)
                .containsExactly(
                        tuple(MatchEventType.MATCH_STARTED, result),
                        tuple(MatchEventType.SCORE_CHANGED, result),
                        tuple(MatchEventType.MATCH_FINISHED, result));
        assertThat(Instant.parse(redis.opsForValue().get("ingest:caught-up-until")))
                .isBetween(Instant.now().minusSeconds(60), Instant.now());
        assertThat(redis.getExpire("ingest:caught-up-until")).isEqualTo(-1);
    }

    private void pollWith(MatchSnapshot... liveMatches) {
        when(provider.fetchLiveMatches()).thenReturn(List.of(liveMatches));
        pollLiveMatches.run();
    }

    /** The tests share the topics, so each one looks only at its own match. */
    private static List<ConsumerRecord<String, String>> messagesOf(
            String matchId, String topic, int partitions) {
        return readAll(topic, partitions).stream()
                .filter(message -> message.key().equals(matchId))
                .toList();
    }

    /** Reads the topic from the start to its current end. */
    private static List<ConsumerRecord<String, String>> readAll(String topic, int partitions) {
        Map<String, Object> config = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(
                config, new StringDeserializer(), new StringDeserializer())) {
            var topicPartitions = consumer.partitionsFor(topic).stream()
                    .map(info -> new TopicPartition(
                            info.topic(), info.partition()))
                    .toList();
            assertThat(topicPartitions).hasSize(partitions);
            consumer.assign(topicPartitions);
            consumer.seekToBeginning(topicPartitions);
            long expected = consumer.endOffsets(topicPartitions).values().stream()
                    .mapToLong(Long::longValue).sum();

            List<ConsumerRecord<String, String>> messages = new ArrayList<>();
            long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
            while (messages.size() < expected && System.nanoTime() < deadline) {
                consumer.poll(Duration.ofMillis(200)).forEach(messages::add);
            }
            return messages;
        }
    }
}
