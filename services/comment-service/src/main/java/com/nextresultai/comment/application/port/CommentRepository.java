package com.nextresultai.comment.application.port;

import com.nextresultai.comment.domain.Comment;
import com.nextresultai.comment.domain.MatchId;
import com.nextresultai.comment.domain.NewComment;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Stores the comments. */
public interface CommentRepository {

    /** Stores the comment and returns it with its new id. */
    Comment add(NewComment comment);

    Optional<Comment> findById(long id);

    /**
     * Returns comments of a match, newest first, with the deleted ones.
     *
     * @param beforeId only comments older than this one, or {@code null} to start with the newest
     */
    List<Comment> findNewest(MatchId matchId, Long beforeId, int limit);

    /** Returns {@code false} if the comment was already deleted. Then nothing changes. */
    boolean markDeleted(long id, Instant deletedAt);
}
