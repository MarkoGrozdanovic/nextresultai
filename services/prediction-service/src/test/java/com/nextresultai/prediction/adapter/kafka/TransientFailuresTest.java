package com.nextresultai.prediction.adapter.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.nextresultai.events.EventJson;
import java.sql.SQLException;
import java.util.stream.Stream;
import org.apache.kafka.common.errors.TimeoutException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.listener.ListenerExecutionFailedException;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;

class TransientFailuresTest {

    static Stream<Exception> databaseProblems() {
        return Stream.of(
                new CannotCreateTransactionException("no connection"),
                new DataAccessResourceFailureException("connection lost"),
                new CannotAcquireLockException("deadlock"),
                new QueryTimeoutException("too slow"),
                new RecoverableDataAccessException("try again"));
    }

    @ParameterizedTest
    @MethodSource("databaseProblems")
    void databaseProblemsAreTransient(Exception failure) {
        assertThat(TransientFailures.isTransient(failure)).isTrue();
        assertThat(TransientFailures.isTransient(
                new ListenerExecutionFailedException("wrapped by Spring Kafka", failure))).isTrue();
    }

    @Test
    void aFailedPublishIsTransient() {
        assertThat(TransientFailures.isTransient(new KafkaException(
                "Send failed", new TimeoutException("no broker")))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"08006", "40P01", "53300", "57P01"})
    void aTransientSqlStateIsFoundInsideAGeneralException(String sqlState) {
        assertThat(TransientFailures.isTransient(withSqlState(sqlState))).isTrue();
    }

    /** 22021: invalid character, 23502: missing value, 42P01: missing table, 57014: cancelled. */
    @ParameterizedTest
    @ValueSource(strings = {"22021", "23502", "42P01", "57014"})
    void otherSqlStatesArePermanent(String sqlState) {
        assertThat(TransientFailures.isTransient(withSqlState(sqlState))).isFalse();
    }

    static Stream<Exception> badDataAndBugs() {
        return Stream.of(
                new DataIntegrityViolationException("value too long"),
                new TransactionSystemException("commit failed", new SQLException("no state")),
                new IllegalArgumentException("event is required"),
                new IllegalStateException("bug"),
                new NullPointerException());
    }

    @ParameterizedTest
    @MethodSource("badDataAndBugs")
    void badDataAndBugsArePermanent(Exception failure) {
        assertThat(TransientFailures.isTransient(failure)).isFalse();
    }

    @Test
    void unreadableJsonIsPermanent() {
        assertThat(catchThrowable(() -> EventJson.fromJson("not json")))
                .isNotNull()
                .matches(failure -> !TransientFailures.isTransient(failure));
    }

    private static Exception withSqlState(String sqlState) {
        return new JpaSystemException(
                new RuntimeException(new SQLException("wrapped by Hibernate", sqlState)));
    }
}
