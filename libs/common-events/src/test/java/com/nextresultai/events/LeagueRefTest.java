package com.nextresultai.events;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class LeagueRefTest {

    @Test
    void requiresId() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new LeagueRef(null, "Premier League", "England"))
                .withMessage("league id is required");
    }

    @Test
    void requiresName() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new LeagueRef("39", null, "England"))
                .withMessage("league name is required");
    }

    @Test
    void requiresCountry() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new LeagueRef("39", "Premier League", null))
                .withMessage("league country is required");
    }
}
