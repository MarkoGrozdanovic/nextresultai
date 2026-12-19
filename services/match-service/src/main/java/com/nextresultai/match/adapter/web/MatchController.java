package com.nextresultai.match.adapter.web;

import com.nextresultai.events.Sport;
import com.nextresultai.match.application.port.MatchQueries;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Read access to the matches. */
@RestController
@RequestMapping(path = "/api/matches", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Matches", description = "Live and upcoming matches and results. The status UNKNOWN "
        + "means that a match should have started or ended long ago, but no update arrived.")
class MatchController {

    private static final int LAST_YEAR = 9999;

    private final MatchQueries matches;
    private final Clock clock;

    MatchController(MatchQueries matches, Clock clock) {
        this.matches = matches;
        this.clock = clock;
    }

    @GetMapping("/live")
    @Operation(summary = "Matches in play, grouped by league")
    @ApiResponse(responseCode = "200")
    @ApiResponse(responseCode = "400", description = "Invalid sport", content = @Content(
            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    List<LiveLeagueResponse> live(
            @Parameter(description = "All sports if missing")
            @RequestParam(required = false) Sport sport) {
        Instant now = clock.instant();
        return LiveLeagueResponse.groupByLeague(matches.findInPlay(sport).stream()
                .filter(match -> !match.isStale(now))
                .map(match -> MatchResponse.from(match, now))
                .toList());
    }

    @GetMapping
    @Operation(summary = "Matches of one day, sorted by kickoff")
    @ApiResponse(responseCode = "200")
    @ApiResponse(responseCode = "400", description = "Invalid date, sport or time zone",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    List<MatchResponse> day(
            @Parameter(description = "Day in the time zone, today if missing",
                    example = "2026-12-20")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate date,
            @Parameter(description = "All sports if missing")
            @RequestParam(required = false) Sport sport,
            @Parameter(description = "Time zone that decides when the day starts and ends",
                    example = "Europe/Belgrade", schema = @Schema(type = "string"))
            @RequestParam(defaultValue = "UTC") ZoneId tz) {
        Instant now = clock.instant();
        LocalDate day = date != null ? date : LocalDate.ofInstant(now, tz);
        if (day.getYear() < 1 || day.getYear() > LAST_YEAR) {
            // Java accepts years that PostgreSQL cannot store.
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The year of 'date' must be between 1 and " + LAST_YEAR);
        }
        // Not simply 24 hours: a day is shorter or longer when the clocks change.
        Instant start = day.atStartOfDay(tz).toInstant();
        Instant end = day.plusDays(1).atStartOfDay(tz).toInstant();
        return matches.findByKickoffBetween(start, end, sport).stream()
                .map(match -> MatchResponse.from(match, now))
                .toList();
    }

    @GetMapping("/{matchId}")
    @Operation(summary = "One match")
    @ApiResponse(responseCode = "200")
    @ApiResponse(responseCode = "404", description = "Unknown match", content = @Content(
            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    MatchResponse one(
            @Parameter(description = "Id with the provider", example = "sim:7")
            @PathVariable String matchId) {
        return matches.findById(matchId)
                .map(match -> MatchResponse.from(match, clock.instant()))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "There is no match with the id " + matchId));
    }
}
