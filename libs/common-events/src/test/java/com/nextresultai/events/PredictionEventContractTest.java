package com.nextresultai.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Protects the JSON format of prediction events, like {@link MatchEventContractTest}. */
class PredictionEventContractTest {

    private static final String CONTRACT = "/contracts/prediction-event-v1.json";
    private static final PredictionEvent EVENT = new PredictionEvent(1, "api-football:1035045",
            TestEvents.OCCURRED_AT, MatchEventType.SCORE_CHANGED,
            0.75, 0.1875, 0.0625, 2.5, 1.25, 2, 1);

    @Test
    void readsContractFile() throws IOException {
        assertThat(EventJson.predictionFromJson(contractJson())).isEqualTo(EVENT);
    }

    @Test
    void writesExactlyTheContractFormat() throws IOException {
        JsonMapper plainMapper = JsonMapper.shared();

        assertThat(plainMapper.readTree(EventJson.predictionToJson(EVENT)))
                .isEqualTo(plainMapper.readTree(contractJson()));
    }

    @Test
    void rejectsAMissingProbability() throws IOException {
        String json = contractJson().replace("\"homeWin\": 0.75,", "");

        assertThatExceptionOfType(JacksonException.class)
                .isThrownBy(() -> EventJson.predictionFromJson(json));
    }

    @Test
    void rejectsProbabilitiesThatDoNotAddUpToOne() {
        assertThatIllegalArgumentException().isThrownBy(() -> new PredictionEvent(1, "sim:7",
                TestEvents.OCCURRED_AT, MatchEventType.SCORE_CHANGED, 0.5, 0.5, 0.5, 1, 1, 1, 1));
    }

    private static String contractJson() throws IOException {
        try (InputStream file = PredictionEventContractTest.class.getResourceAsStream(CONTRACT)) {
            assertThat(file).as(CONTRACT).isNotNull();
            return new String(file.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
