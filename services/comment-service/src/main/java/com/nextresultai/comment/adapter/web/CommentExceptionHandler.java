package com.nextresultai.comment.adapter.web;

import com.nextresultai.comment.application.CommentNotFoundException;
import com.nextresultai.comment.application.DeletionForbiddenException;
import com.nextresultai.comment.application.RateLimitExceededException;
import com.nextresultai.comment.application.port.CommentEventPublisher.PublishingFailedException;
import com.nextresultai.comment.domain.InvalidInputException;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Turns the errors of this service into problem details. Spring Boot does the same for the errors
 * of Spring MVC, such as unreadable JSON.
 */
@RestControllerAdvice
class CommentExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(CommentExceptionHandler.class);

    @ExceptionHandler
    ProblemDetail invalid(InvalidInputException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    /** Comes from the security filters. The reason is only in the header WWW-Authenticate. */
    @ExceptionHandler
    ProblemDetail unauthorized(AuthenticationException e) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.UNAUTHORIZED, "A valid access token is required");
    }

    /** Comes from the security filters too. */
    @ExceptionHandler
    ProblemDetail forbidden(AccessDeniedException e) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.FORBIDDEN, "Your account does not have the role for this request");
    }

    @ExceptionHandler
    ProblemDetail forbidden(DeletionForbiddenException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail notFound(CommentNotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> tooMany(RateLimitExceededException e) {
        // Whole seconds, rounded up. Otherwise a client would try again too early.
        long seconds = e.retryAfter().plus(Duration.ofMillis(999)).toSeconds();
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds))
                .body(ProblemDetail.forStatusAndDetail(
                        HttpStatus.TOO_MANY_REQUESTS, e.getMessage()));
    }

    @ExceptionHandler
    ProblemDetail unavailable(PublishingFailedException e) {
        log.error("The change was rolled back", e);
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "Comments cannot be changed at the moment. Try again later");
    }
}
