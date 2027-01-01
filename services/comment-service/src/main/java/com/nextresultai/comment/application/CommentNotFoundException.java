package com.nextresultai.comment.application;

public class CommentNotFoundException extends RuntimeException {

    public CommentNotFoundException(long id) {
        super("There is no comment with the id " + id);
    }
}
