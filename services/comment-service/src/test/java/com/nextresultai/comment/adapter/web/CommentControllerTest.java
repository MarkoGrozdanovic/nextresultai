package com.nextresultai.comment.adapter.web;

import static com.nextresultai.comment.TestComments.FAN;
import static com.nextresultai.comment.TestComments.MARKO;
import static com.nextresultai.comment.TestComments.MATCH;
import static com.nextresultai.comment.TestComments.NOW;
import static com.nextresultai.comment.TestComments.OTHER_FAN;
import static com.nextresultai.comment.TestComments.comment;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nextresultai.comment.adapter.security.KeycloakRoles;
import com.nextresultai.comment.adapter.security.SecurityConfiguration;
import com.nextresultai.comment.application.DeleteComment;
import com.nextresultai.comment.application.PostComment;
import com.nextresultai.comment.application.port.CommentEventPublisher;
import com.nextresultai.comment.application.port.CommentEventPublisher.PublishingFailedException;
import com.nextresultai.comment.application.port.CommentRateLimiter;
import com.nextresultai.comment.application.port.CommentRepository;
import com.nextresultai.comment.domain.NewComment;
import com.nextresultai.comment.domain.User;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Uses the real security rules and use cases. Only the ports are mocks. */
@WebMvcTest(CommentController.class)
@Import(SecurityConfiguration.class)
class CommentControllerTest {

    private static final String VALID = """
            {"matchId": "sim:7", "text": "What a goal!"}""";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CommentRepository comments;

    @MockitoBean
    private CommentRateLimiter rateLimiter;

    @MockitoBean
    private CommentEventPublisher publisher;

    @BeforeEach
    void storeACommentOfFan() {
        when(rateLimiter.tryAcquire(any(), anyInt(), any())).thenReturn(Optional.empty());
        when(comments.findById(1)).thenReturn(Optional.of(comment(1, FAN)));
        when(comments.markDeleted(anyLong(), any())).thenReturn(true);
    }

    @Test
    void anonymousReadsTheComments() throws Exception {
        when(comments.findNewest(MATCH, null, 21)).thenReturn(List.of(comment(1, FAN)));

        mvc.perform(get("/api/comments").param("matchId", "sim:7"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {
                          "comments": [{
                            "id": 1,
                            "matchId": "sim:7",
                            "author": {"id": "id-fan", "name": "fan"},
                            "text": "Comment 1",
                            "createdAt": "2026-12-19T16:07:30Z",
                            "deleted": false
                          }],
                          "nextCursor": null
                        }"""));
    }

    @Test
    void theCursorIsTheLastCommentOfThePage() throws Exception {
        when(comments.findNewest(MATCH, 10L, 3))
                .thenReturn(List.of(comment(9, FAN), comment(8, MARKO), comment(7, FAN)));

        mvc.perform(get("/api/comments").param("matchId", "sim:7")
                        .param("cursor", "10").param("limit", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comments.length()").value(2))
                .andExpect(jsonPath("$.nextCursor").value(8));
    }

    @Test
    void aDeletedCommentHasNoText() throws Exception {
        when(comments.findNewest(MATCH, null, 21))
                .thenReturn(List.of(comment(1, FAN).asDeleted(NOW)));

        mvc.perform(get("/api/comments").param("matchId", "sim:7"))
                .andExpect(jsonPath("$.comments[0].deleted").value(true))
                .andExpect(jsonPath("$.comments[0].text").value(nullValue()));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "matchId=7", "matchId=sim:7&limit=0", "matchId=sim:7&limit=101",
            "matchId=sim:7&cursor=abc"})
    void anInvalidListRequestIsABadRequest(String query) throws Exception {
        expectProblem(mvc.perform(get("/api/comments?" + query)), 400);
    }

    @Test
    void anonymousMayNotPost() throws Exception {
        expectProblem(mvc.perform(postComment(VALID)), 401)
                .andExpect(header().string("WWW-Authenticate", startsWith("Bearer")));
        verifyNoInteractions(comments);
    }

    @Test
    void aUserPostsWithTheNameFromTheToken() throws Exception {
        NewComment expected = new NewComment(MATCH, FAN, "What a goal!", NOW);
        when(comments.add(expected)).thenReturn(comment(1, FAN));

        mvc.perform(postComment("""
                        {"matchId": "sim:7", "text": " What a goal! ", "authorId": "id-marko"}""")
                        .with(tokenOf(FAN, "user")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.author.name").value("fan"));
    }

    @Test
    void aTokenWithoutTheRoleUserMayNotPost() throws Exception {
        expectProblem(mvc.perform(postComment(VALID).with(tokenOf(FAN))), 403);
        verifyNoInteractions(comments);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"matchId\": \"sim:7\", \"text\": \"  \"}", "{\"matchId\": \"sim:7\"}",
            "{\"text\": \"What a goal!\"}", "null", "not json"})
    void anInvalidCommentIsABadRequest(String body) throws Exception {
        expectProblem(mvc.perform(postComment(body).with(tokenOf(FAN, "user"))), 400);
        verify(comments, never()).add(any());
    }

    @Test
    void tooManyCommentsTellWhenToTryAgain() throws Exception {
        when(rateLimiter.tryAcquire(any(), anyInt(), any()))
                .thenReturn(Optional.of(Duration.ofMillis(11_200)));

        expectProblem(mvc.perform(postComment(VALID).with(tokenOf(FAN, "user"))), 429)
                .andExpect(header().string("Retry-After", "12"));
    }

    @Test
    void aFailedEventIsServiceUnavailable() throws Exception {
        when(comments.add(any())).thenReturn(comment(1, FAN));
        doThrow(new PublishingFailedException(null))
                .when(publisher).publish(any());

        expectProblem(mvc.perform(postComment(VALID).with(tokenOf(FAN, "user"))), 503);
    }

    @Test
    void anonymousMayNotDelete() throws Exception {
        expectProblem(mvc.perform(delete("/api/comments/1")), 401);
        verifyNoInteractions(comments);
    }

    @Test
    void theAuthorDeletes() throws Exception {
        mvc.perform(delete("/api/comments/1").with(tokenOf(FAN, "user")))
                .andExpect(status().isNoContent());

        verify(comments).markDeleted(1, NOW);
    }

    @Test
    void anotherUserMayNotDelete() throws Exception {
        expectProblem(mvc.perform(
                delete("/api/comments/1").with(tokenOf(OTHER_FAN, "user"))), 403);
        verify(comments, never()).markDeleted(anyLong(), any());
    }

    @Test
    void anAdminDeletesTheCommentOfAnotherUser() throws Exception {
        mvc.perform(delete("/api/comments/1").with(tokenOf(MARKO, "user", "admin")))
                .andExpect(status().isNoContent());

        verify(comments).markDeleted(1, NOW);
    }

    @Test
    void anUnknownCommentIsNotFound() throws Exception {
        expectProblem(mvc.perform(
                delete("/api/comments/2").with(tokenOf(MARKO, "user", "admin"))), 404);
    }

    private static MockHttpServletRequestBuilder postComment(String body) {
        return post("/api/comments").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    /** The roles go through the real converter, as in a token of Keycloak. */
    private static JwtRequestPostProcessor tokenOf(User user, String... roles) {
        return jwt()
                .jwt(token -> token.subject(user.id())
                        .claim("preferred_username", user.name())
                        .claim("realm_access", Map.of("roles", List.of(roles))))
                .authorities(new KeycloakRoles());
    }

    private static ResultActions expectProblem(ResultActions result, int status) throws Exception {
        return result
                .andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.detail").isNotEmpty());
    }

    @TestConfiguration
    static class UseCases {

        private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

        @Bean
        PostComment postComment(CommentRepository comments, CommentRateLimiter rateLimiter,
                CommentEventPublisher publisher) {
            return new PostComment(comments, rateLimiter, publisher, CLOCK);
        }

        @Bean
        DeleteComment deleteComment(CommentRepository comments, CommentEventPublisher publisher) {
            return new DeleteComment(comments, publisher, CLOCK);
        }
    }
}
