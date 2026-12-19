package com.nextresultai.events;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class MatchStatusTest {

    private static final Set<MatchStatus> IN_PLAY = Set.of(MatchStatus.LIVE, MatchStatus.HALFTIME);

    @ParameterizedTest
    @EnumSource
    void onlyLiveAndHalftimeAreInPlay(MatchStatus status) {
        assertThat(status.isInPlay()).isEqualTo(IN_PLAY.contains(status));
    }
}
