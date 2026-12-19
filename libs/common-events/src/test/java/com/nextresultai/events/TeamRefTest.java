package com.nextresultai.events;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class TeamRefTest {

    @Test
    void requiresId() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new TeamRef(null, "Arsenal"))
                .withMessage("team id is required");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new TeamRef(" ", "Arsenal"))
                .withMessage("team id must not be blank");
    }

    @Test
    void requiresName() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new TeamRef("42", null))
                .withMessage("team name is required");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new TeamRef("42", ""))
                .withMessage("team name must not be blank");
    }
}
