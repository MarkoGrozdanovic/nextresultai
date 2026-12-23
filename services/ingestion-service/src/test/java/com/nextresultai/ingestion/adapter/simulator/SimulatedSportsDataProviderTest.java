package com.nextresultai.ingestion.adapter.simulator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.events.MatchStatus;
import com.nextresultai.events.Sport;
import com.nextresultai.ingestion.application.port.SportsDataProvider;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SimulatedSportsDataProviderTest {

    private static final Instant NOW = Instant.parse("2026-12-19T15:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 19);

    @Test
    void liveMatchesAreInPlayWithStaggeredKickoffs() {
        List<MatchSnapshot> live = providerAt(NOW).fetchLiveMatches();

        assertThat(live).hasSizeBetween(2, 5).allSatisfy(match -> {
            assertThat(match.matchId()).startsWith("sim:");
            assertThat(match.status().isInPlay()).isTrue();
            assertThat(match.homeScore()).isNotNull();
            assertThat(match.clock()).isNotBlank();
            assertThat(match.home()).isNotEqualTo(match.away());
        });
        assertThat(live).extracting(MatchSnapshot::kickoff).doesNotHaveDuplicates();
    }

    @Test
    void sameSeedGivesSameMatchesAfterRestart() {
        assertThat(providerAt(NOW).fetchLiveMatches())
                .isEqualTo(providerAt(NOW).fetchLiveMatches());
    }

    @Test
    void neverRunsOutOfLiveMatches() {
        for (int minute = 0; minute < 24 * 60; minute += 7) {
            assertThat(providerAt(NOW.plus(Duration.ofMinutes(minute))).fetchLiveMatches())
                    .isNotEmpty();
        }
    }

    @Test
    void announcedMatchIsPlayedAndFinished() {
        MatchSnapshot fixture = providerAt(NOW).fetchFixtures(TODAY).getLast();
        Instant kickoff = fixture.kickoff();

        MatchSnapshot started = matchAt(kickoff, fixture.matchId());
        MatchSnapshot finished = matchAt(kickoff.plus(Duration.ofMinutes(4)), fixture.matchId());

        assertThat(fixture.status()).isEqualTo(MatchStatus.SCHEDULED);
        assertThat(fixture.homeScore()).isNull();
        assertThat(started.status()).isEqualTo(MatchStatus.LIVE);
        assertThat(started.homeScore()).isZero();
        assertThat(started.awayScore()).isZero();
        assertThat(finished.status()).isEqualTo(MatchStatus.FINISHED);
        assertThat(finished.clock()).isNull();
        assertThat(Stream.of(started, finished)).allSatisfy(match -> {
            assertThat(match.home()).isEqualTo(fixture.home());
            assertThat(match.away()).isEqualTo(fixture.away());
            assertThat(match.kickoff()).isEqualTo(kickoff);
        });
    }

    @Test
    void speedSetsHowFastMatchesArePlayed() {
        MatchSnapshot football = providerAt(NOW).fetchFixtures(TODAY).stream()
                .filter(match -> match.sport() == Sport.FOOTBALL)
                .findFirst().orElseThrow();
        Instant later = football.kickoff().plusSeconds(10);

        assertThat(provider(later, 60).fetchMatch(football.matchId()).orElseThrow().clock())
                .isEqualTo("11'");
        assertThat(provider(later, 120).fetchMatch(football.matchId()).orElseThrow().clock())
                .isEqualTo("21'");
    }

    @Test
    void announcesOnlyMatchesWithinTheHorizon() {
        List<MatchSnapshot> fixtures = providerAt(NOW).fetchFixtures(TODAY);

        assertThat(fixtures).hasSize(241)
                .allMatch(match -> !match.kickoff().isBefore(NOW))
                .allMatch(match -> !match.kickoff().isAfter(NOW.plus(Duration.ofHours(2))));
        assertThat(fixtures).extracting(MatchSnapshot::sport).contains(Sport.values());
        assertThat(fixtures).extracting(match -> match.league().country())
                .contains("England", "USA", "Spain", "Germany", "Italy", "Serbia", "Turkey");
        assertThat(providerAt(NOW).fetchFixtures(TODAY.plusDays(1))).isEmpty();
        assertThat(providerAt(NOW).fetchFixtures(TODAY.minusDays(1))).isEmpty();
    }

    @Test
    void splitsTheHorizonAtMidnight() {
        SportsDataProvider provider = providerAt(Instant.parse("2026-12-19T23:00:00Z"));

        assertThat(provider.fetchFixtures(TODAY)).hasSize(120)
                .allMatch(match -> dateOf(match).equals(TODAY));
        assertThat(provider.fetchFixtures(TODAY.plusDays(1))).hasSize(121)
                .allMatch(match -> dateOf(match).equals(TODAY.plusDays(1)));
    }

    @Test
    void returnsPastMatchesAsTheyWereAnnounced() {
        List<MatchSnapshot> fixtures = providerAt(NOW).fetchFixtures(TODAY);
        Instant later = NOW.plus(Duration.ofHours(6));

        List<MatchSnapshot> past =
                providerAt(later).fetchMatches(NOW, NOW.plus(Duration.ofHours(2)));

        assertThat(past).allMatch(match -> match.status() == MatchStatus.FINISHED);
        assertThat(past).extracting(MatchSnapshot::matchId, MatchSnapshot::kickoff,
                        MatchSnapshot::home, MatchSnapshot::away)
                .containsExactlyElementsOf(fixtures.stream()
                        .map(match -> tuple(match.matchId(), match.kickoff(),
                                match.home(), match.away()))
                        .toList());
    }

    @ParameterizedTest
    @ValueSource(strings = {"api-football:30", "sim:31", "sim:abc"})
    void doesNotKnowOtherMatches(String matchId) {
        assertThat(providerAt(NOW).fetchMatch(matchId)).isEmpty();
    }

    private static LocalDate dateOf(MatchSnapshot match) {
        return LocalDate.ofInstant(match.kickoff(), ZoneOffset.UTC);
    }

    private static MatchSnapshot matchAt(Instant time, String matchId) {
        return providerAt(time).fetchMatch(matchId).orElseThrow();
    }

    private static SportsDataProvider providerAt(Instant time) {
        return provider(time, 60);
    }

    private static SportsDataProvider provider(Instant time, int speed) {
        SimulatorProperties properties = new SimulatorProperties(
                42, speed, Duration.ofSeconds(30), Duration.ofHours(2));
        return new SimulatedSportsDataProvider(properties, Clock.fixed(time, ZoneOffset.UTC),
                kickoffSecond -> new Random(42 + kickoffSecond));
    }
}
