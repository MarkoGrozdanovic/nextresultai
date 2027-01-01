package com.nextresultai.comment;

import com.nextresultai.comment.domain.Comment;
import com.nextresultai.comment.domain.MatchId;
import com.nextresultai.comment.domain.User;
import java.time.Instant;

/** Valid sample data. */
public final class TestComments {

    public static final Instant NOW = Instant.parse("2026-12-19T16:07:30Z");
    public static final MatchId MATCH = new MatchId("sim:7");

    public static final User MARKO = new User("id-marko", "marko", true);
    public static final User FAN = new User("id-fan", "fan", false);
    public static final User OTHER_FAN = new User("id-other", "other", false);

    private TestComments() {
    }

    public static Comment comment(long id, User author) {
        return new Comment(id, MATCH.value(), author.id(), author.name(), "Comment " + id, NOW, null);
    }
}
