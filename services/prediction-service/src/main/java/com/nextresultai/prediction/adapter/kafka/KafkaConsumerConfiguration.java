package com.nextresultai.prediction.adapter.kafka;

import com.nextresultai.events.Topics;
import java.time.Duration;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;
import org.springframework.util.backoff.BackOff;
import org.springframework.util.backoff.ExponentialBackOff;

/**
 * Decides what happens to an event that could not be processed, in the same way as the match
 * service (ADR 5), and creates the dead-letter topics. The ingestion service creates the event
 * topics.
 */
@Configuration(proxyBeanMethods = false)
class KafkaConsumerConfiguration {

    private static final long FIRST_RETRY_MS = 500;
    private static final long LONGEST_PAUSE_MS = 10_000;
    private static final int RETRIES_OF_PERMANENT_FAILURES = 3;

    /** Longer than the Kafka default of 7 days, so there is time to find and fix the cause. */
    private static final Duration DEAD_LETTER_RETENTION = Duration.ofDays(30);

    /**
     * Retries a transient failure until it is over, for example while the database is down. The
     * partition waits, so no event is skipped. After a few retries, any other failure goes to the
     * dead-letter topic, so it does not block the events behind it.
     */
    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaOperations<?, ?> kafka) {
        DefaultErrorHandler errorHandler =
                new DefaultErrorHandler(deadLetterRecoverer(kafka), untilItSucceeds());
        errorHandler.setBackOffFunction((event, failure) ->
                TransientFailures.isTransient(failure) ? untilItSucceeds() : aFewTimes());
        return errorHandler;
    }

    /** If publishing fails, the offset is not committed and the event is delivered again. */
    private static ConsumerRecordRecoverer deadLetterRecoverer(KafkaOperations<?, ?> kafka) {
        // Partition -1 lets the key decide, so the events of one match stay in order.
        DeadLetterPublishingRecoverer publisher = new DeadLetterPublishingRecoverer(kafka,
                (event, failure) -> new TopicPartition(Topics.deadLetter(event.topic()), -1));
        publisher.setLogRecoveryRecord(true);
        return (event, failure) -> {
            // Spring Kafka chooses the number of retries at the first failure, and again only if
            // the class of the exception changes. The last failure can still be a transient one.
            if (TransientFailures.isTransient(failure)) {
                throw new KafkaException("Not a dead letter, the failure is transient", failure);
            }
            publisher.accept(event, failure);
        };
    }

    private static BackOff untilItSucceeds() {
        ExponentialBackOff backOff = new ExponentialBackOff(FIRST_RETRY_MS, 2);
        backOff.setMaxInterval(LONGEST_PAUSE_MS);
        return backOff;
    }

    private static BackOff aFewTimes() {
        ExponentialBackOff backOff =
                new ExponentialBackOffWithMaxRetries(RETRIES_OF_PERMANENT_FAILURES);
        backOff.setInitialInterval(FIRST_RETRY_MS);
        backOff.setMultiplier(2);
        return backOff;
    }

    @Bean
    NewTopic matchEventsDeadLetterTopic() {
        return deadLetterTopic(Topics.MATCH_EVENTS);
    }

    @Bean
    NewTopic fixtureEventsDeadLetterTopic() {
        return deadLetterTopic(Topics.FIXTURE_EVENTS);
    }

    /** The match service creates the same topics. Creating an existing topic changes nothing. */
    private static NewTopic deadLetterTopic(String topic) {
        return TopicBuilder.name(Topics.deadLetter(topic)).partitions(3).replicas(1)
                .config(TopicConfig.RETENTION_MS_CONFIG,
                        Long.toString(DEAD_LETTER_RETENTION.toMillis()))
                .build();
    }
}
