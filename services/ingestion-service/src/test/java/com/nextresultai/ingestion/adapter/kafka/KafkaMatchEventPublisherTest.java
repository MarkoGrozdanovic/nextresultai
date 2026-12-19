package com.nextresultai.ingestion.adapter.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.MatchEventType;
import com.nextresultai.ingestion.TestMatches;
import com.nextresultai.ingestion.application.port.EventPublishingException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.kafka.core.KafkaTemplate;

class KafkaMatchEventPublisherTest {

    private static final Set<MatchEventType> FIXTURE_TYPES = Set.of(
            MatchEventType.MATCH_SCHEDULED, MatchEventType.MATCH_RESCHEDULED,
            MatchEventType.MATCH_CANCELLED);

    @ParameterizedTest
    @EnumSource
    void choosesTopicByType(MatchEventType type) {
        assertThat(KafkaMatchEventPublisher.topicOf(type))
                .isEqualTo(FIXTURE_TYPES.contains(type) ? "fixture-events" : "match-events");
    }

    @Test
    @SuppressWarnings("unchecked")
    void reportsFailedDelivery() {
        KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
        when(kafka.send(anyString(), anyString(), anyString())).thenReturn(
                CompletableFuture.failedFuture(new IllegalStateException("not acknowledged")));
        MatchEvent event = MatchEvent.create(MatchEventType.MATCH_SCHEDULED,
                Instant.parse("2026-12-19T10:00:00Z"), "sim", TestMatches.scheduled());

        assertThatExceptionOfType(EventPublishingException.class).isThrownBy(
                () -> new KafkaMatchEventPublisher(kafka).publish(List.of(event)));
    }
}
