package com.nextresultai.comment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class MatchIdTest {

    @ParameterizedTest
    @ValueSource(strings = {"sim:1797723360", "api-football:1035045"})
    void acceptsAnIdWithItsProvider(String value) {
        assertThat(new MatchId(value).value()).isEqualTo(value);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"7", "sim:", ":7", "sim:7 ", "sim:7\n", "sim:<b>", "sim:7\u0000"})
    void rejectsEverythingElse(String value) {
        assertThatExceptionOfType(InvalidInputException.class)
                .isThrownBy(() -> new MatchId(value));
    }
}
