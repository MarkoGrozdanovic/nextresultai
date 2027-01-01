package com.nextresultai.comment.adapter.web;

import com.nextresultai.comment.adapter.security.KeycloakRoles;
import com.nextresultai.comment.adapter.security.SecurityConfiguration;
import com.nextresultai.comment.application.DeleteComment;
import com.nextresultai.comment.application.PostComment;
import com.nextresultai.comment.application.port.CommentRepository;
import com.nextresultai.comment.domain.InvalidInputException;
import com.nextresultai.comment.domain.MatchId;
import com.nextresultai.comment.domain.User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Reads, writes and deletes comments. Each write is one transaction. */
@RestController
@RequestMapping(path = "/api/comments", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Comments", description = "Comments of users on matches")
@SecurityScheme(name = "keycloak", type = SecuritySchemeType.HTTP, scheme = "bearer",
        bearerFormat = "JWT", description = "Access token of Keycloak")
class CommentController {

    static final int MAX_LIMIT = 100;

    private final CommentRepository comments;
    private final PostComment postComment;
    private final DeleteComment deleteComment;

    CommentController(
            CommentRepository comments, PostComment postComment, DeleteComment deleteComment) {
        this.comments = comments;
        this.postComment = postComment;
        this.deleteComment = deleteComment;
    }

    @GetMapping
    @Operation(summary = "Comments on one match, newest first",
            description = "Deleted comments are included without their text. An unknown match has "
                    + "no comments.")
    @ApiResponse(responseCode = "200")
    @ApiResponse(responseCode = "400", description = "Invalid match id, cursor or limit",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public CommentPageResponse list(
            @Parameter(description = "Id with the provider", example = "sim:7")
            @RequestParam String matchId,
            @Parameter(description = "'nextCursor' of the page before. Missing for the first page")
            @RequestParam(required = false) Long cursor,
            @Parameter(description = "Number of comments, from 1 to " + MAX_LIMIT)
            @RequestParam(defaultValue = "20") int limit) {
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new InvalidInputException(
                    "'limit' must be between 1 and " + MAX_LIMIT + ", but was " + limit);
        }
        return CommentPageResponse.from(
                comments.findNewest(new MatchId(matchId), cursor, limit + 1), limit);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    @Operation(summary = "Write a comment", description = "At most 5 per minute and user.",
            security = @SecurityRequirement(name = "keycloak"))
    @ApiResponse(responseCode = "201")
    @ApiResponse(responseCode = "400", description = "Invalid match id or text",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "No valid token",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "The user does not have the role 'user'",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429",
            description = "Too many comments. 'Retry-After' has the seconds to wait",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public CommentResponse post(@RequestBody PostCommentRequest request,
            @Parameter(hidden = true) JwtAuthenticationToken authentication) {
        return CommentResponse.from(postComment.post(
                new MatchId(request.matchId()), request.text(), userOf(authentication)));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    @Operation(summary = "Delete a comment",
            description = "Only for its author and administrators. The comment stays in the list "
                    + "without its text. Deleting it again changes nothing.",
            security = @SecurityRequirement(name = "keycloak"))
    @ApiResponse(responseCode = "204")
    @ApiResponse(responseCode = "401", description = "No valid token",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "The comment of another user",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Unknown comment",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public void delete(@PathVariable long id,
            @Parameter(hidden = true) JwtAuthenticationToken authentication) {
        deleteComment.delete(id, userOf(authentication));
    }

    /** The author always comes from the token, never from the request. */
    private static User userOf(JwtAuthenticationToken authentication) {
        Jwt token = authentication.getToken();
        return new User(
                token.getSubject(),
                token.getClaimAsString(SecurityConfiguration.USERNAME_CLAIM),
                authentication.getAuthorities()
                        .contains(KeycloakRoles.authority(KeycloakRoles.ADMIN)));
    }

    record PostCommentRequest(
            @Schema(example = "sim:7") String matchId,
            @Schema(description = "1 to 500 characters of plain text", example = "What a goal!")
            String text) {
    }
}
