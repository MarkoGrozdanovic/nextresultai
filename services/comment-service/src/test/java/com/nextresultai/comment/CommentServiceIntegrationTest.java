package com.nextresultai.comment;

import static com.nextresultai.comment.TestComments.FAN;
import static com.nextresultai.comment.TestComments.MARKO;
import static com.nextresultai.comment.TestComments.OTHER_FAN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nextresultai.comment.application.port.CommentEventPublisher;
import com.nextresultai.comment.application.port.CommentEventPublisher.PublishingFailedException;
import com.nextresultai.comment.domain.User;
import com.nextresultai.events.CommentEvent;
import com.nextresultai.events.CommentEventType;
import com.nextresultai.events.EventJson;
import com.nextresultai.events.Topics;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Runs the real application against Kafka, PostgreSQL and Redis, with signed tokens of
 * {@link TestIdentityProvider}.
 *
 * <p>{@code @Testcontainers} comes first, so its containers stop after the context is closed.
 */
@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext
class CommentServiceIntegrationTest {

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

    private static TestIdentityProvider keycloak;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private StringRedisTemplate redis;

    @MockitoSpyBean
    private CommentEventPublisher publisher;

    @DynamicPropertySource
    static void keySet(DynamicPropertyRegistry properties) throws IOException {
        keycloak = new TestIdentityProvider();
        properties.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                keycloak::jwkSetUri);
    }

    @AfterAll
    static void stopKeycloak() {
        keycloak.stop();
    }

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE comments");
        redis.delete(redis.keys("comment:*"));
    }

    @Test
    void storesListsAndDeletesACommentAndPublishesBoth() throws Exception {
        String match = "sim:1";
        long id = postedId(FAN, match, "<b>Goal</b> ⚽");

        list(match, "").andExpect(status().isOk())
                .andExpect(jsonPath("$.comments[0].id").value(id))
                .andExpect(jsonPath("$.comments[0].text").value("<b>Goal</b> ⚽"))
                .andExpect(jsonPath("$.comments[0].author.id").value(FAN.id()))
                .andExpect(jsonPath("$.comments[0].author.name").value("fan"));

        remove(OTHER_FAN, id).andExpect(status().isForbidden());
        remove(FAN, id).andExpect(status().isNoContent());
        remove(MARKO, id).andExpect(status().isNoContent());

        list(match, "")
                .andExpect(jsonPath("$.comments.length()").value(1))
                .andExpect(jsonPath("$.comments[0].deleted").value(true))
                .andExpect(jsonPath("$.comments[0].text").value(nullValue()));

        List<CommentEvent> events = eventsOf(match);
        // The second deletion changed nothing, so it sent nothing.
        assertThat(events).extracting(CommentEvent::type).containsExactly(
                CommentEventType.COMMENT_CREATED, CommentEventType.COMMENT_DELETED);
        assertThat(events).extracting(CommentEvent::commentId).containsOnly(id);
        assertThat(events.get(0).text()).isEqualTo("<b>Goal</b> ⚽");
        assertThat(events.get(0).createdAt()).isEqualTo(events.get(1).createdAt());
    }

    @Test
    void pagesAreNewestFirstAndDoNotMoveWhenACommentIsAdded() throws Exception {
        String match = "sim:2";
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            ids.add(0, (int) postedId(FAN, match, "Comment " + i));
        }
        postedId(MARKO, "sim:20", "On another match");

        String first = list(match, "&limit=2")
                .andExpect(jsonPath("$.comments[*].id").value(contains(ids.get(0), ids.get(1))))
                .andReturn().getResponse().getContentAsString();
        postedId(MARKO, match, "Written in between");

        int cursor = JsonPath.read(first, "$.nextCursor");
        list(match, "&limit=3&cursor=" + cursor)
                .andExpect(jsonPath("$.comments[*].id")
                        .value(contains(ids.get(2), ids.get(3), ids.get(4))))
                .andExpect(jsonPath("$.nextCursor").value(nullValue()));
    }

    @Test
    void theSixthCommentWithinAMinuteIsRefused() throws Exception {
        String match = "sim:3";
        for (int i = 0; i < 5; i++) {
            write(FAN, match, "Comment " + i).andExpect(status().isCreated());
        }

        write(FAN, match, "Too much").andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
        write(MARKO, match, "Another user").andExpect(status().isCreated());

        assertThat(rowsOf(match)).isEqualTo(6);
    }

    @Test
    void aCommentIsNotStoredWhenItsEventFails() throws Exception {
        String match = "sim:4";
        doThrow(new PublishingFailedException(null)).when(publisher).publish(any());

        write(FAN, match, "Lost").andExpect(status().isServiceUnavailable());

        assertThat(rowsOf(match)).isZero();
    }

    @Test
    void onlyTokensOfOurRealmForOurApiAreValid() throws Exception {
        String expired = keycloak.tokenOf(FAN, claims ->
                claims.expirationTime(Date.from(Instant.now().minusSeconds(120))));
        List<String> invalid = List.of(
                keycloak.tokenOf(FAN, claims -> claims.issuer("http://keycloak:8080/realms/nextresultai")),
                keycloak.tokenOf(FAN, claims -> claims.audience("account")),
                keycloak.tokenOf(FAN, claims -> claims.audience((String) null)),
                keycloak.tokenOf(FAN, claims -> claims.claim("preferred_username", null)),
                expired,
                keycloak.forgedTokenOf(FAN));

        for (String token : invalid) {
            write(token, "sim:5", "Not allowed").andExpect(status().isUnauthorized());
        }
        write(keycloak.tokenOf(FAN), "sim:5", "Allowed").andExpect(status().isCreated());
    }

    @Test
    void healthAndApiDocsNeedNoToken() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/comments'].post.parameters").doesNotExist());
    }

    private ResultActions write(User user, String matchId, String text) throws Exception {
        return write(keycloak.tokenOf(user), matchId, text);
    }

    private ResultActions write(String token, String matchId, String text) throws Exception {
        return mvc.perform(post("/api/comments")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"matchId": "%s", "text": "%s"}""".formatted(matchId, text)));
    }

    private long postedId(User user, String matchId, String text) throws Exception {
        String json = write(user, matchId, text).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.<Number>read(json, "$.id").longValue();
    }

    private ResultActions remove(User user, long id) throws Exception {
        return mvc.perform(delete("/api/comments/" + id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + keycloak.tokenOf(user)));
    }

    private ResultActions list(String matchId, String parameters) throws Exception {
        return mvc.perform(get("/api/comments?matchId=" + matchId + parameters));
    }

    private int rowsOf(String matchId) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM comments WHERE match_id = ?", Integer.class, matchId);
    }

    /** Reads everything that is in the topic now. The key must be the match id. */
    private static List<CommentEvent> eventsOf(String matchId) {
        Map<String, Object> settings = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        try (var consumer = new KafkaConsumer<>(
                settings, new StringDeserializer(), new StringDeserializer())) {
            List<TopicPartition> partitions = consumer.partitionsFor(Topics.COMMENT_EVENTS).stream()
                    .map(info -> new TopicPartition(info.topic(), info.partition()))
                    .toList();
            consumer.assign(partitions);
            consumer.seekToBeginning(partitions);
            Map<TopicPartition, Long> ends = consumer.endOffsets(partitions);
            List<CommentEvent> events = new ArrayList<>();
            while (partitions.stream().anyMatch(p -> consumer.position(p) < ends.get(p))) {
                for (ConsumerRecord<String, String> message
                        : consumer.poll(Duration.ofMillis(200))) {
                    if (message.key().equals(matchId)) {
                        events.add(EventJson.commentFromJson(message.value()));
                    }
                }
            }
            return events;
        }
    }
}
