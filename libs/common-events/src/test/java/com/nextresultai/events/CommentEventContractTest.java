package com.nextresultai.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Protects the JSON format of comment events, like {@link MatchEventContractTest}. */
class CommentEventContractTest {

    private static final String CREATED_CONTRACT = "/contracts/comment-created-event-v1.json";
    private static final String DELETED_CONTRACT = "/contracts/comment-deleted-event-v1.json";
    private static final Instant DELETED_AT = Instant.parse("2026-12-19T16:09:00Z");

    private static final CommentEvent CREATED =
            event(CommentEventType.COMMENT_CREATED, TestEvents.OCCURRED_AT, "What a goal!");
    private static final CommentEvent DELETED =
            event(CommentEventType.COMMENT_DELETED, DELETED_AT, null);

    static Stream<Arguments> contracts() {
        return Stream.of(
                Arguments.of(CREATED_CONTRACT, CREATED),
                Arguments.of(DELETED_CONTRACT, DELETED));
    }

    @ParameterizedTest
    @MethodSource("contracts")
    void readsContractFile(String file, CommentEvent event) throws IOException {
        assertThat(EventJson.commentFromJson(read(file))).isEqualTo(event);
    }

    @ParameterizedTest
    @MethodSource("contracts")
    void writesExactlyTheContractFormat(String file, CommentEvent event) throws IOException {
        JsonMapper plainMapper = JsonMapper.shared();

        assertThat(plainMapper.readTree(EventJson.commentToJson(event)))
                .isEqualTo(plainMapper.readTree(read(file)));
    }

    @Test
    void rejectsAMissingAuthor() throws IOException {
        String json = read(CREATED_CONTRACT).replace("\"authorName\": \"fan\",", "");

        assertThatExceptionOfType(JacksonException.class)
                .isThrownBy(() -> EventJson.commentFromJson(json))
                .withMessageContaining("authorName is required");
    }

    @Test
    void rejectsANewCommentWithoutText() {
        assertThatIllegalArgumentException().isThrownBy(() ->
                event(CommentEventType.COMMENT_CREATED, TestEvents.OCCURRED_AT, null));
    }

    @Test
    void rejectsTheTextOfADeletedComment() {
        assertThatIllegalArgumentException().isThrownBy(() ->
                event(CommentEventType.COMMENT_DELETED, DELETED_AT, "What a goal!"));
    }

    private static CommentEvent event(CommentEventType type, Instant occurredAt, String text) {
        return new CommentEvent(1, type, occurredAt, 42, "api-football:1035045",
                "8d1f6a52-3c0e-4b7d-9f21-6a5b4c3d2e1f", "fan", text, TestEvents.OCCURRED_AT);
    }

    private static String read(String path) throws IOException {
        try (InputStream file = CommentEventContractTest.class.getResourceAsStream(path)) {
            assertThat(file).as(path).isNotNull();
            return new String(file.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
