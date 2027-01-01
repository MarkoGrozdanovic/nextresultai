package com.nextresultai.comment.config;

import com.nextresultai.comment.application.DeleteComment;
import com.nextresultai.comment.application.PostComment;
import com.nextresultai.comment.application.port.CommentEventPublisher;
import com.nextresultai.comment.application.port.CommentRateLimiter;
import com.nextresultai.comment.application.port.CommentRepository;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Creates the application objects, which do not know Spring. */
@Configuration(proxyBeanMethods = false)
class CommentConfiguration {

    @Bean
    PostComment postComment(CommentRepository comments, CommentRateLimiter rateLimiter,
            CommentEventPublisher publisher, Clock clock) {
        return new PostComment(comments, rateLimiter, publisher, clock);
    }

    @Bean
    DeleteComment deleteComment(
            CommentRepository comments, CommentEventPublisher publisher, Clock clock) {
        return new DeleteComment(comments, publisher, clock);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
