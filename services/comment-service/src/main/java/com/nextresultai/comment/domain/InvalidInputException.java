package com.nextresultai.comment.domain;

/** The user sent something that breaks a rule. The message is written for the user. */
public class InvalidInputException extends RuntimeException {

    public InvalidInputException(String message) {
        super(message);
    }
}
