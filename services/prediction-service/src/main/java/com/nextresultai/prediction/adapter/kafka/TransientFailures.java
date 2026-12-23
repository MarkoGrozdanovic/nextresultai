package com.nextresultai.prediction.adapter.kafka;

import java.sql.SQLException;
import java.util.List;
import org.apache.kafka.common.errors.RetriableException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.transaction.CannotCreateTransactionException;

/**
 * Recognizes failures that pass without a change to the event or the code, such as a database or
 * broker that is down. Every other failure counts as permanent.
 */
final class TransientFailures {

    private static final List<Class<? extends Exception>> TYPES = List.of(
            CannotCreateTransactionException.class,     // no database connection
            DataAccessResourceFailureException.class,   // connection lost
            TransientDataAccessException.class,         // timeouts, locks and deadlocks
            RecoverableDataAccessException.class,
            RetriableException.class);                  // Kafka down while publishing an event

    /**
     * Beginnings of PostgreSQL error codes. A lost connection is sometimes reported only as a
     * general exception with one of these codes in its cause.
     */
    private static final List<String> SQL_STATES = List.of(
            "08",    // connection failure
            "40",    // transaction rolled back, for example after a deadlock
            "53",    // out of connections, memory or disk space
            "57P");  // server is shutting down or starting up

    private TransientFailures() {
    }

    /** Checks the failure and all its causes. */
    static boolean isTransient(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (hasTransientType(cause) || hasTransientState(cause)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasTransientType(Throwable cause) {
        return TYPES.stream().anyMatch(type -> type.isInstance(cause));
    }

    private static boolean hasTransientState(Throwable cause) {
        return cause instanceof SQLException sql && sql.getSQLState() != null
                && SQL_STATES.stream().anyMatch(sql.getSQLState()::startsWith);
    }
}
