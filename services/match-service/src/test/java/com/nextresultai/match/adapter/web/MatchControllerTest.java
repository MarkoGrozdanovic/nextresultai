package com.nextresultai.match.adapter.web;

import static com.nextresultai.match.TestMatchEvents.KICKOFF;
import static com.nextresultai.match.TestMatchEvents.finished;
import static com.nextresultai.match.TestMatchEvents.live;
import static com.nextresultai.match.TestMatchEvents.scheduled;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nextresultai.events.LeagueRef;
import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.events.MatchStatus;
import com.nextresultai.events.Sport;
import com.nextresultai.match.application.port.MatchQueries;
import com.nextresultai.match.domain.Match;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(MatchController.class)
class MatchControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private MatchQueries matches;

    @MockitoBean
    private Clock clock;

    @BeforeEach
    void setTime() {
        setTime(KICKOFF);
    }

    @Test
    void liveGroupsTheMatchesByLeague() throws Exception {
        LeagueRef laLiga = new LeagueRef("140", "La Liga", "Spain");
        when(matches.findInPlay(Sport.FOOTBALL)).thenReturn(stored(
                live("sim:1", 1, 0, "20'"),
                live("sim:2", 0, 0, "5'"),
                inLeague(laLiga, live("sim:3", 2, 2, "70'"))));

        mvc.perform(get("/api/matches/live").param("sport", "FOOTBALL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].league.id").value("sim:39"))
                .andExpect(jsonPath("$[0].league.country").value("England"))
                .andExpect(jsonPath("$[0].matches[0].id").value("sim:1"))
                .andExpect(jsonPath("$[0].matches[0].clock").value("20'"))
                .andExpect(jsonPath("$[0].matches[1].id").value("sim:2"))
                .andExpect(jsonPath("$[1].league.name").value("La Liga"))
                .andExpect(jsonPath("$[1].matches.length()").value(1));
    }

    @Test
    void liveLeavesOutStaleMatches() throws Exception {
        setTime(KICKOFF.plus(Duration.ofHours(5)));
        when(matches.findInPlay(null)).thenReturn(stored(live("sim:1", 1, 0, "20'")));

        mvc.perform(get("/api/matches/live"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void dayReturnsTheMatchesInTheGivenOrder() throws Exception {
        when(matches.findByKickoffBetween(
                Instant.parse("2026-12-19T00:00:00Z"), Instant.parse("2026-12-20T00:00:00Z"),
                Sport.FOOTBALL))
                .thenReturn(stored(finished("sim:1", 2, 1), scheduled("sim:2")));

        mvc.perform(get("/api/matches").param("date", "2026-12-19").param("sport", "FOOTBALL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value("sim:1"))
                .andExpect(jsonPath("$[0].homeScore").value(2))
                .andExpect(jsonPath("$[0].status").value("FINISHED"))
                .andExpect(jsonPath("$[1].id").value("sim:2"))
                .andExpect(jsonPath("$[1].status").value("SCHEDULED"));
    }

    /** In Belgrade, the clocks change on 29 March 2026, so this day has only 23 hours. */
    @Test
    void dayStartsAndEndsAtMidnightOfTheTimeZone() throws Exception {
        mvc.perform(get("/api/matches").param("date", "2026-03-29").param("tz", "Europe/Belgrade"))
                .andExpect(status().isOk());

        verify(matches).findByKickoffBetween(
                Instant.parse("2026-03-28T23:00:00Z"), Instant.parse("2026-03-29T22:00:00Z"),
                null);
    }

    @Test
    void dayIsTodayInTheTimeZoneByDefault() throws Exception {
        setTime(Instant.parse("2026-12-19T23:30:00Z"));

        mvc.perform(get("/api/matches").param("tz", "Europe/Belgrade"))
                .andExpect(status().isOk());

        verify(matches).findByKickoffBetween(
                Instant.parse("2026-12-19T23:00:00Z"), Instant.parse("2026-12-20T23:00:00Z"),
                null);
    }

    @Test
    void dayShowsAStaleMatchAsUnknown() throws Exception {
        setTime(KICKOFF.plus(Duration.ofHours(4)));
        when(matches.findByKickoffBetween(any(), any(), any()))
                .thenReturn(stored(scheduled("sim:1")));

        mvc.perform(get("/api/matches").param("date", "2026-12-19"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("UNKNOWN"));
    }

    @Test
    void oneReturnsTheMatch() throws Exception {
        when(matches.findById("sim:1")).thenReturn(Optional.of(stored(scheduled("sim:1")).get(0)));

        mvc.perform(get("/api/matches/sim:1"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {
                          "id": "sim:1",
                          "sport": "FOOTBALL",
                          "league": {"id": "sim:39", "name": "Premier League", "country": "England"},
                          "kickoff": "2026-12-19T15:00:00Z",
                          "home": {"id": "sim:42", "name": "Arsenal"},
                          "away": {"id": "sim:49", "name": "Chelsea"},
                          "homeScore": null,
                          "awayScore": null,
                          "status": "SCHEDULED",
                          "clock": null
                        }
                        """));
    }

    @Test
    void oneShowsAStaleLiveMatchAsUnknownWithItsScoreButNoClock() throws Exception {
        setTime(KICKOFF.plus(Duration.ofHours(5)));
        when(matches.findById("sim:1"))
                .thenReturn(Optional.of(stored(live("sim:1", 1, 0, "20'")).get(0)));

        mvc.perform(get("/api/matches/sim:1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNKNOWN"))
                .andExpect(jsonPath("$.homeScore").value(1))
                .andExpect(jsonPath("$.clock").isEmpty());
    }

    /** Fails if a new status is missing in the response. */
    @ParameterizedTest
    @EnumSource
    void everyStatusOfAFreshMatchIsShownUnchanged(MatchStatus status) throws Exception {
        MatchSnapshot match = scheduled("sim:1");
        when(matches.findById("sim:1")).thenReturn(Optional.of(stored(new MatchSnapshot(
                match.matchId(), match.sport(), match.league(), match.kickoff(), match.home(),
                match.away(), null, null, status, null)).get(0)));

        mvc.perform(get("/api/matches/sim:1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(status.name()));
    }

    @Test
    void oneReturnsAProblemIfTheMatchIsUnknown() throws Exception {
        when(matches.findById("sim:404")).thenReturn(Optional.empty());

        mvc.perform(get("/api/matches/sim:404"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.detail").value("There is no match with the id sim:404"));
    }

    @ParameterizedTest
    @CsvSource({
            "/api/matches/live, sport, CHESS",
            "/api/matches, sport, CHESS",
            "/api/matches, date, 2026-02-30",
            "/api/matches, date, tomorrow",
            "/api/matches, date, +999999999-12-31",
            "/api/matches, tz, Mars/Base",
    })
    void invalidParametersReturnAProblem(String path, String name, String value) throws Exception {
        mvc.perform(get(path).param(name, value))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.detail").value(containsString(name)));
    }

    private void setTime(Instant now) {
        when(clock.instant()).thenReturn(now);
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
    }

    private static List<Match> stored(MatchSnapshot... snapshots) {
        return List.of(snapshots).stream().map(match -> new Match(match, KICKOFF)).toList();
    }

    private static MatchSnapshot inLeague(LeagueRef league, MatchSnapshot match) {
        return new MatchSnapshot(match.matchId(), match.sport(), league, match.kickoff(),
                match.home(), match.away(), match.homeScore(), match.awayScore(), match.status(),
                match.clock());
    }
}
