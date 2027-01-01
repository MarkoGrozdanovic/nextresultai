package com.nextresultai.comment.application;

public class DeletionForbiddenException extends RuntimeException {

    public DeletionForbiddenException() {
        super("Only the author or an administrator may delete this comment");
    }
}
