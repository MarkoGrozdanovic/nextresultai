package com.nextresultai.comment.application;

import static com.nextresultai.comment.TestComments.FAN;
import static com.nextresultai.comment.TestComments.MARKO;
import static com.nextresultai.comment.TestComments.NOW;
import static com.nextresultai.comment.TestComments.OTHER_FAN;
import static com.nextresultai.comment.TestComments.comment;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.nextresultai.comment.application.port.CommentEventPublisher;
import com.nextresultai.comment.application.port.CommentRepository;
import com.nextresultai.comment.domain.Comment;
import com.nextresultai.comment.domain.User;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class DeleteCommentTest {

    private final CommentRepository comments = mock();
    private final CommentEventPublisher publisher = mock();
    private final DeleteComment deleteComment =
            new DeleteComment(comments, publisher, Clock.fixed(NOW, ZoneOffset.UTC));
    private final Comment comment = comment(1, FAN);

    @BeforeEach
    void storeComment() {
        when(comments.findById(1)).thenReturn(Optional.of(comment));
    }

    static Stream<User> allowed() {
        return Stream.of(FAN, MARKO);
    }

    @ParameterizedTest
    @MethodSource("allowed")
    void theAuthorAndAnAdminDeleteAndPublish(User user) {
        when(comments.markDeleted(1, NOW)).thenReturn(true);

        deleteComment.delete(1, user);

        verify(publisher).publish(comment.asDeleted(NOW));
    }

    @Test
    void anotherUserIsRefused() {
        assertThatExceptionOfType(DeletionForbiddenException.class)
                .isThrownBy(() -> deleteComment.delete(1, OTHER_FAN));
        verify(comments, never()).markDeleted(anyLong(), any());
        verifyNoInteractions(publisher);
    }

    @Test
    void anUnknownCommentIsNotFound() {
        assertThatExceptionOfType(CommentNotFoundException.class)
                .isThrownBy(() -> deleteComment.delete(2, MARKO));
    }

    @Test
    void aSecondDeletionPublishesNothing() {
        when(comments.markDeleted(1, NOW)).thenReturn(false);

        deleteComment.delete(1, FAN);

        verifyNoInteractions(publisher);
    }
}
