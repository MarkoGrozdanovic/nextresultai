package com.nextresultai.livegateway;

import static com.nextresultai.livegateway.TestMatchEvents.goal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.nextresultai.events.EventJson;
import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.Topics;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import org.testcontainers.kafka.KafkaContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Runs the real application against Kafka, with a STOMP client in place of the browser. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class LiveGatewayIntegrationTest {

    private static final String LIVE = "/topic/matches/live";
    private static final String ALLOWED_ORIGIN = "http://localhost:5173";
    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    @LocalServerPort
    private int port;

    @Autowired
    private KafkaTemplate<String, String> kafka;

    private final WebSocketStompClient client =
            new WebSocketStompClient(new StandardWebSocketClient());
    private StompSession session;

    @BeforeEach
    void connectClient() throws Exception {
        session = connect(ALLOWED_ORIGIN);
    }

    @AfterEach
    void stopClient() {
        client.stop();
    }

    @Test
    void pushesAnEventToTheSubscribersOfAllMatchesAndOfTheMatch() {
        List<JsonNode> live = subscribeAndWait(LIVE, "sim:100");
        List<JsonNode> single = subscribeAndWait("/topic/matches/sim:1", "sim:1");
        live.clear();
        single.clear();

        publish(goal("sim:1", 2, 1));
        publish(goal("sim:2", 0, 1));

        await().atMost(TIMEOUT).untilAsserted(() ->
                assertThat(updatesOf("sim:2", live)).hasSize(1));
        // Field names and formats are what the frontend relies on.
        JsonNode expected = JsonMapper.shared().readTree("""
                {"matchId": "sim:1", "type": "SCORE_CHANGED", "sport": "FOOTBALL",
                 "league": "Premier League", "homeTeam": "Arsenal", "awayTeam": "Chelsea",
                 "homeScore": 2, "awayScore": 1, "status": "LIVE", "clock": "67'",
                 "occurredAt": "2026-12-19T16:07:30Z"}""");
        assertThat(updatesOf("sim:1", live)).last().isEqualTo(expected);
        await().atMost(TIMEOUT).untilAsserted(() ->
                assertThat(single).isNotEmpty().last().isEqualTo(expected));
        assertThat(updatesOf("sim:2", single)).isEmpty();
    }

    @Test
    void skipsInvalidMessages() {
        List<JsonNode> live = subscribeAndWait(LIVE, "sim:101");
        String valid = EventJson.toJson(goal("sim:3", 1, 0));
        String negativeScore = valid.replace("\"homeScore\":1", "\"homeScore\":-1");
        assertThat(negativeScore).isNotEqualTo(valid);

        kafka.send(Topics.MATCH_EVENTS, "sim:3", "not json").join();
        kafka.send(Topics.MATCH_EVENTS, "sim:3", negativeScore).join();
        kafka.send(Topics.MATCH_EVENTS, "sim:3", null).join();
        kafka.send(Topics.MATCH_EVENTS, "sim:3", valid).join();

        await().atMost(TIMEOUT).untilAsserted(() ->
                assertThat(updatesOf("sim:3", live)).hasSize(1));
    }

    @Test
    void disconnectsAClientThatSendsAMessage() throws Exception {
        List<JsonNode> live = subscribeAndWait(LIVE, "sim:102");
        StompSession attacker = connect(ALLOWED_ORIGIN);

        attacker.send(LIVE, "{\"matchId\":\"sim:4\"}".getBytes(StandardCharsets.UTF_8));

        await().atMost(TIMEOUT).until(() -> !attacker.isConnected());
        // A later event arrives, but the false one does not.
        publish(goal("sim:5", 1, 0));
        await().atMost(TIMEOUT).untilAsserted(() ->
                assertThat(updatesOf("sim:5", live)).hasSize(1));
        assertThat(updatesOf("sim:4", live)).isEmpty();
    }

    @Test
    void refusesOtherOrigins() {
        assertThatThrownBy(() -> connect("http://evil.example"))
                .hasStackTraceContaining("403");
    }

    private StompSession connect(String origin) throws Exception {
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        headers.setOrigin(origin);
        return client.connectAsync("ws://localhost:" + port + "/ws", headers,
                new StompSessionHandlerAdapter() { }).get(10, TimeUnit.SECONDS);
    }

    /**
     * Subscribes, then publishes events of the given match until one arrives. The broker does not
     * confirm subscriptions, and the consumer skips events from before it got its partition, so
     * this is the only sign that both are ready.
     */
    private List<JsonNode> subscribeAndWait(String destination, String warmUpMatchId) {
        List<JsonNode> received = new CopyOnWriteArrayList<>();
        session.subscribe(destination, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return byte[].class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                received.add(JsonMapper.shared().readTree((byte[]) payload));
            }
        });
        await().atMost(TIMEOUT).pollInterval(Duration.ofMillis(200)).until(() -> {
            publish(goal(warmUpMatchId, 0, 0));
            return !received.isEmpty();
        });
        return received;
    }

    private static List<JsonNode> updatesOf(String matchId, List<JsonNode> updates) {
        return updates.stream()
                .filter(update -> update.path("matchId").asString().equals(matchId))
                .toList();
    }

    private void publish(MatchEvent event) {
        kafka.send(Topics.MATCH_EVENTS, event.match().matchId(), EventJson.toJson(event)).join();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class KafkaConfiguration {

        /**
         * The same image as in docker-compose.yml. As a bean it stops after the Kafka clients,
         * which would otherwise wait for it at shutdown.
         */
        @Bean
        @ServiceConnection
        KafkaContainer kafkaContainer() {
            return new KafkaContainer("apache/kafka:4.4.0")
                    .withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "false");
        }

        /** In production the ingestion service creates it. One partition keeps the test ordered. */
        @Bean
        NewTopic matchEventsTopic() {
            return TopicBuilder.name(Topics.MATCH_EVENTS).partitions(1).replicas(1).build();
        }
    }
}
