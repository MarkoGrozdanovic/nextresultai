package com.nextresultai.match.adapter.kafka;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;
import tools.jackson.core.JacksonException;

/** Decides what happens to an event that could not be stored. */
@Configuration(proxyBeanMethods = false)
class KafkaConsumerConfiguration {

    private static final long FIRST_RETRY_MS = 500;
    private static final long LONGEST_PAUSE_MS = 10_000;

    /**
     * Retries an event until it is stored, for example while the database is down. The default
     * handler would skip it after a few attempts.
     *
     * <p>An event that cannot be read will never succeed. It is logged and skipped, so that it does
     * not block the events behind it.
     */
    @Bean
    DefaultErrorHandler kafkaErrorHandler() {
        ExponentialBackOff backOff = new ExponentialBackOff(FIRST_RETRY_MS, 2);
        backOff.setMaxInterval(LONGEST_PAUSE_MS);
        DefaultErrorHandler errorHandler = new DefaultErrorHandler(backOff);
        errorHandler.addNotRetryableExceptions(
                JacksonException.class, IllegalArgumentException.class);
        return errorHandler;
    }
}
