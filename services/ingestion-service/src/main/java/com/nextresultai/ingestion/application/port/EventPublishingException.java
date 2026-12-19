package com.nextresultai.ingestion.application.port;

/** Thrown when events could not be published. Some events of the same call may have been sent. */
public class EventPublishingException extends RuntimeException {

    public EventPublishingException(String message, Throwable cause) {
        super(message, cause);
    }
}
