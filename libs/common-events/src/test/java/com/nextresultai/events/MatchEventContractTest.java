package com.nextresultai.events;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * Protects the JSON format that other services rely on.
 *
 * <p>If a test fails here, the format changed. Follow the versioning rules in ADR 3 before you
 * touch the JSON file.
 */
class MatchEventContractTest {

    private static final String CONTRACT = "/contracts/match-event-v1.json";

    @Test
    void readsContractFile() throws IOException {
        assertThat(EventJson.fromJson(contractJson())).isEqualTo(TestEvents.scoreChanged());
    }

    /** Reading alone would miss new fields, because unknown and optional fields do not fail. */
    @Test
    void writesExactlyTheContractFormat() throws IOException {
        JsonMapper plainMapper = JsonMapper.shared();

        assertThat(plainMapper.readTree(EventJson.toJson(TestEvents.scoreChanged())))
                .isEqualTo(plainMapper.readTree(contractJson()));
    }

    private static String contractJson() throws IOException {
        try (InputStream file = MatchEventContractTest.class.getResourceAsStream(CONTRACT)) {
            assertThat(file).as(CONTRACT).isNotNull();
            return new String(file.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
