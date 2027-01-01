package com.nextresultai.comment.domain;

import static com.nextresultai.comment.TestComments.FAN;
import static com.nextresultai.comment.TestComments.MARKO;
import static com.nextresultai.comment.TestComments.NOW;
import static com.nextresultai.comment.TestComments.OTHER_FAN;
import static com.nextresultai.comment.TestComments.comment;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CommentTest {

    private final Comment comment = comment(1, FAN);

    @Test
    void onlyTheAuthorAndAdministratorsMayDelete() {
        assertThat(comment.canBeDeletedBy(FAN)).isTrue();
        assertThat(comment.canBeDeletedBy(MARKO)).isTrue();
        assertThat(comment.canBeDeletedBy(OTHER_FAN)).isFalse();
    }

    @Test
    void anotherUserWithTheSameNameIsNotTheAuthor() {
        assertThat(comment.canBeDeletedBy(new User("id-new", FAN.name(), false))).isFalse();
    }

    @Test
    void isDeletedOnlyAfterTheDeletion() {
        assertThat(comment.isDeleted()).isFalse();
        assertThat(comment.asDeleted(NOW).isDeleted()).isTrue();
    }
}
