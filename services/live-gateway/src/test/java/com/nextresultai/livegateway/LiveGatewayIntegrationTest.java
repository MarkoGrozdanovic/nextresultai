package com.nextresultai.livegateway;

import static com.nextresultai.livegateway.TestMatchEvents.OCCURRED_AT;
import static com.nextresultai.livegateway.TestMatchEvents.goal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.nextresultai.events.CommentEvent;
import com.nextresultai.events.CommentEventType;
import com.nextresultai.events.EventJson;
import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.MatchEventType;
import com.nextresultai.events.PredictionEvent;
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
    private static final String LIVE_PREDICTIONS = "/topic/predictions/live";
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
    void forwardsAPredictionToTheSubscribersOfAllPredictionsAndOfTheMatch() {
        List<JsonNode> live = subscribeAndWait(LIVE_PREDICTIONS, "sim:103");
        List<JsonNode> single = subscribeAndWait("/topic/predictions/sim:6", "sim:6");
        live.clear();
        single.clear();

        publish(prediction("sim:6", 0.75));
        publish(prediction("sim:7", 0.5));

        await().atMost(TIMEOUT).untilAsserted(() ->
                assertThat(updatesOf("sim:7", live)).hasSize(1));
        // Field names and formats are what the frontend relies on.
        JsonNode expected = JsonMapper.shared().readTree("""
                {"version": 1, "matchId": "sim:6", "occurredAt": "2026-12-19T16:07:30Z",
                 "trigger": "SCORE_CHANGED", "homeWin": 0.75, "draw": 0.0, "awayWin": 0.25,
                 "expectedHomeScore": 2.5, "expectedAwayScore": 1.25,
                 "likelyHomeScore": 2, "likelyAwayScore": 1}""");
        assertThat(updatesOf("sim:6", live)).last().isEqualTo(expected);
        await().atMost(TIMEOUT).untilAsserted(() ->
                assertThat(single).isNotEmpty().last().isEqualTo(expected));
        assertThat(updatesOf("sim:7", single)).isEmpty();
    }

    @Test
    void skipsInvalidPredictions() {
        List<JsonNode> live = subscribeAndWait(LIVE_PREDICTIONS, "sim:104");
        String valid = EventJson.predictionToJson(prediction("sim:8", 0.75));
        String wrongSum = valid.replace("\"homeWin\":0.75", "\"homeWin\":0.9");
        assertThat(wrongSum).isNotEqualTo(valid);

        kafka.send(Topics.PREDICTION_EVENTS, "sim:8", "not json").join();
        kafka.send(Topics.PREDICTION_EVENTS, "sim:8", wrongSum).join();
        kafka.send(Topics.PREDICTION_EVENTS, "sim:8", null).join();
        kafka.send(Topics.PREDICTION_EVENTS, "sim:8", valid).join();

        await().atMost(TIMEOUT).untilAsserted(() ->
                assertThat(updatesOf("sim:8", live)).hasSize(1));
    }

    @Test
    void forwardsNewAndDeletedCommentsOnlyToTheSubscribersOfTheMatch() {
        List<JsonNode> received = subscribeAndWait("/topic/comments/sim:9", "sim:9");
        received.clear();

        publish(comment("sim:10", 41, "Another match"));
        publish(comment("sim:9", 42, "What a <b>goal</b>!"));
        publish(deletedComment("sim:9", 42));

        await().atMost(TIMEOUT).untilAsserted(() ->
                assertThat(commentsWithId(42, received)).hasSize(2));
        // Field names and formats are what the frontend relies on.
        assertThat(commentsWithId(42, received)).containsExactly(
                JsonMapper.shared().readTree("""
                        {"version": 1, "type": "COMMENT_CREATED",
                         "occurredAt": "2026-12-19T16:07:30Z", "commentId": 42,
                         "matchId": "sim:9", "authorId": "fan-id", "authorName": "fan",
                         "text": "What a <b>goal</b>!", "createdAt": "2026-12-19T16:07:30Z"}"""),
                JsonMapper.shared().readTree("""
                        {"version": 1, "type": "COMMENT_DELETED",
                         "occurredAt": "2026-12-19T16:07:30Z", "commentId": 42,
                         "matchId": "sim:9", "authorId": "fan-id", "authorName": "fan",
                         "text": null, "createdAt": "2026-12-19T16:07:30Z"}"""));
        assertThat(commentsWithId(41, received)).isEmpty();
    }

    @Test
    void skipsInvalidComments() {
        List<JsonNode> received = subscribeAndWait("/topic/comments/sim:11", "sim:11");
        String valid = EventJson.commentToJson(comment("sim:11", 43, "Valid"));
        String withoutText = valid.replace("\"Valid\"", "null");
        assertThat(withoutText).isNotEqualTo(valid);

        kafka.send(Topics.COMMENT_EVENTS, "sim:11", "not json").join();
        kafka.send(Topics.COMMENT_EVENTS, "sim:11", withoutText).join();
        kafka.send(Topics.COMMENT_EVENTS, "sim:11", null).join();
        kafka.send(Topics.COMMENT_EVENTS, "sim:11", valid).join();

        await().atMost(TIMEOUT).untilAsserted(() ->
                assertThat(commentsWithId(43, received)).hasSize(1));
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
            // One of the three reaches the destination, whichever kind it is.
            publish(goal(warmUpMatchId, 0, 0));
            publish(prediction(warmUpMatchId, 0.5));
            publish(comment(warmUpMatchId, 1, "Warm-up"));
            return !received.isEmpty();
        });
        return received;
    }

    private static List<JsonNode> updatesOf(String matchId, List<JsonNode> updates) {
        return updates.stream()
                .filter(update -> update.path("matchId").asString().equals(matchId))
                .toList();
    }

    private static List<JsonNode> commentsWithId(long id, List<JsonNode> comments) {
        return comments.stream()
                .filter(comment -> comment.path("commentId").asLong() == id)
                .toList();
    }

    private void publish(MatchEvent event) {
        kafka.send(Topics.MATCH_EVENTS, event.match().matchId(), EventJson.toJson(event)).join();
    }

    private void publish(PredictionEvent event) {
        kafka.send(Topics.PREDICTION_EVENTS, event.matchId(), EventJson.predictionToJson(event))
                .join();
    }

    private void publish(CommentEvent event) {
        kafka.send(Topics.COMMENT_EVENTS, event.matchId(), EventJson.commentToJson(event)).join();
    }

    private static CommentEvent comment(String matchId, long id, String text) {
        return new CommentEvent(CommentEvent.CURRENT_VERSION, CommentEventType.COMMENT_CREATED,
                OCCURRED_AT, id, matchId, "fan-id", "fan", text, OCCURRED_AT);
    }

    private static CommentEvent deletedComment(String matchId, long id) {
        return new CommentEvent(CommentEvent.CURRENT_VERSION, CommentEventType.COMMENT_DELETED,
                OCCURRED_AT, id, matchId, "fan-id", "fan", null, OCCURRED_AT);
    }

    private static PredictionEvent prediction(String matchId, double homeWin) {
        return new PredictionEvent(PredictionEvent.CURRENT_VERSION, matchId, OCCURRED_AT,
                MatchEventType.SCORE_CHANGED, homeWin, 0, 1 - homeWin, 2.5, 1.25, 2, 1);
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

        /** In production the prediction service creates it. */
        @Bean
        NewTopic predictionEventsTopic() {
            return TopicBuilder.name(Topics.PREDICTION_EVENTS).partitions(1).replicas(1).build();
        }

        /** In production the comment service creates it. */
        @Bean
        NewTopic commentEventsTopic() {
            return TopicBuilder.name(Topics.COMMENT_EVENTS).partitions(1).replicas(1).build();
        }
    }
}
