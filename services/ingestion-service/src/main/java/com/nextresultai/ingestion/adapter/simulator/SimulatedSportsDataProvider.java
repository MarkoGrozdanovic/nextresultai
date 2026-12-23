package com.nextresultai.ingestion.adapter.simulator;

import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.events.MatchStatus;
import com.nextresultai.events.TeamRef;
import com.nextresultai.ingestion.application.port.SportsDataProvider;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.LongFunction;
import java.util.random.RandomGenerator;

/**
 * Invents football and basketball matches, without an end.
 *
 * <p>A new match kicks off at a fixed interval, and its id is its kickoff time in epoch seconds.
 * The whole match is calculated from that id and the current time, so this class keeps no state:
 * after a restart, the same matches continue where they should be.
 */
class SimulatedSportsDataProvider implements SportsDataProvider {

    private static final String ID_PREFIX = "sim:";

    /** More game time than any match needs, even with many overtimes. */
    private static final Duration LONGEST_MATCH = Duration.ofHours(4);

    private final Clock clock;
    private final int speed;
    private final long kickoffInterval;
    private final Duration fixtureHorizon;
    private final LongFunction<RandomGenerator> randomForMatch;

    /**
     * @param randomForMatch creates the random numbers of a match from its kickoff second. It must
     *                       return the same sequence every time it gets the same argument.
     */
    SimulatedSportsDataProvider(SimulatorProperties properties, Clock clock,
            LongFunction<RandomGenerator> randomForMatch) {
        this.clock = clock;
        this.speed = properties.speed();
        this.kickoffInterval = properties.kickoffInterval().toSeconds();
        this.fixtureHorizon = properties.fixtureHorizon();
        this.randomForMatch = randomForMatch;
    }

    @Override
    public List<MatchSnapshot> fetchLiveMatches() {
        Instant now = clock.instant();
        Instant earliestKickoff = now.minus(LONGEST_MATCH.dividedBy(speed));
        return matchesBetween(earliestKickoff, now, now).stream()
                .filter(match -> match.status().isInPlay())
                .toList();
    }

    /** Announces only matches that kick off soon, because there are thousands per day. */
    @Override
    public List<MatchSnapshot> fetchFixtures(LocalDate date) {
        Instant now = clock.instant();
        Instant dayStart = date.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant dayEnd = date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().minusSeconds(1);
        Instant horizon = now.plus(fixtureHorizon);
        return matchesBetween(
                dayStart.isAfter(now) ? dayStart : now,
                dayEnd.isBefore(horizon) ? dayEnd : horizon,
                now);
    }

    @Override
    public List<MatchSnapshot> fetchMatches(Instant from, Instant to) {
        return matchesBetween(from, to, clock.instant());
    }

    @Override
    public Optional<MatchSnapshot> fetchMatch(String matchId) {
        return kickoffSecond(matchId).map(second -> match(second, clock.instant()));
    }

    /** Returns the matches that kick off between two times, both included. */
    private List<MatchSnapshot> matchesBetween(Instant from, Instant to, Instant now) {
        List<MatchSnapshot> matches = new ArrayList<>();
        long first = Math.ceilDiv(from.getEpochSecond(), kickoffInterval) * kickoffInterval;
        for (long second = first; second <= to.getEpochSecond(); second += kickoffInterval) {
            matches.add(match(second, now));
        }
        return matches;
    }

    private Optional<Long> kickoffSecond(String matchId) {
        if (!matchId.startsWith(ID_PREFIX)) {
            return Optional.empty();
        }
        try {
            long second = Long.parseLong(matchId.substring(ID_PREFIX.length()));
            // After a change of the interval, old ids may not belong to a match any more.
            return second % kickoffInterval == 0 ? Optional.of(second) : Optional.empty();
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private MatchSnapshot match(long kickoffSecond, Instant now) {
        RandomGenerator random = randomForMatch.apply(kickoffSecond);
        List<SimulatedLeague> leagues = SimulatedLeague.ALL;
        SimulatedLeague league =
                leagues.get(Math.floorMod(kickoffSecond / kickoffInterval, leagues.size()));

        List<TeamRef> teams = league.teams();
        int home = random.nextInt(teams.size());
        // Skips 1 to size - 1 places, so a team never plays against itself.
        int away = (home + random.nextInt(1, teams.size())) % teams.size();

        Instant kickoff = Instant.ofEpochSecond(kickoffSecond);
        String matchId = ID_PREFIX + kickoffSecond;
        if (now.isBefore(kickoff)) {
            return new MatchSnapshot(matchId, league.sport(), league.league(), kickoff,
                    teams.get(home), teams.get(away), null, null, MatchStatus.SCHEDULED, null);
        }
        long gameSecond = Duration.between(kickoff, now).multipliedBy(speed).toSeconds();
        MatchState state = league.matchPlan().apply(random).stateAt(gameSecond);
        return new MatchSnapshot(matchId, league.sport(), league.league(), kickoff,
                teams.get(home), teams.get(away),
                state.homeScore(), state.awayScore(), state.status(), state.clock());
    }
}
