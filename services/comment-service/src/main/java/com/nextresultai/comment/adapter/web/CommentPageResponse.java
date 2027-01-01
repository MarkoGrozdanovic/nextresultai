package com.nextresultai.comment.adapter.web;

import com.nextresultai.comment.domain.Comment;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** One page of comments, newest first. */
record CommentPageResponse(
        List<CommentResponse> comments,
        @Schema(description = "Value of 'cursor' for the next page. Null on the last page",
                types = {"integer", "null"})
        Long nextCursor) {

    /**
     * @param found up to {@code limit + 1} comments. The extra one only shows that there is another
     *              page
     */
    static CommentPageResponse from(List<Comment> found, int limit) {
        List<Comment> page = found.stream().limit(limit).toList();
        Long nextCursor = found.size() > limit ? page.getLast().id() : null;
        return new CommentPageResponse(
                page.stream().map(CommentResponse::from).toList(), nextCursor);
    }
}
