package com.nextresultai.match.adapter.persistence;

import com.nextresultai.events.LeagueRef;
import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.events.MatchStatus;
import com.nextresultai.events.Sport;
import com.nextresultai.events.TeamRef;
import com.nextresultai.match.domain.Match;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Database row of a match, and its mapping to and from the domain model.
 *
 * <p>Merging a match also inserts or updates its league and teams, because every event carries
 * their current names.
 */
@Entity
@Table(name = "matches")
class MatchEntity {

    @Id
    private String id;
    @Enumerated(EnumType.STRING)
    private Sport sport;
    @ManyToOne(fetch = FetchType.LAZY, optional = false, cascade = CascadeType.MERGE)
    private LeagueEntity league;
    private Instant kickoff;
    @ManyToOne(fetch = FetchType.LAZY, optional = false, cascade = CascadeType.MERGE)
    private TeamEntity homeTeam;
    @ManyToOne(fetch = FetchType.LAZY, optional = false, cascade = CascadeType.MERGE)
    private TeamEntity awayTeam;
    private Integer homeScore;
    private Integer awayScore;
    @Enumerated(EnumType.STRING)
    private MatchStatus status;
    private String clock;
    private Instant lastEventAt;

    /** For JPA only. */
    protected MatchEntity() {
    }

    static MatchEntity fromDomain(Match match) {
        MatchSnapshot snapshot = match.snapshot();
        String prefix = providerPrefix(match.id());
        MatchEntity entity = new MatchEntity();
        entity.id = match.id();
        entity.sport = snapshot.sport();
        entity.league = new LeagueEntity(prefix + snapshot.league().id(),
                snapshot.league().name(), snapshot.league().country());
        entity.kickoff = snapshot.kickoff();
        entity.homeTeam = new TeamEntity(prefix + snapshot.home().id(), snapshot.home().name());
        entity.awayTeam = new TeamEntity(prefix + snapshot.away().id(), snapshot.away().name());
        entity.homeScore = snapshot.homeScore();
        entity.awayScore = snapshot.awayScore();
        entity.status = snapshot.status();
        entity.clock = snapshot.clock();
        entity.lastEventAt = match.lastEventAt();
        return entity;
    }

    Match toDomain() {
        int prefixLength = providerPrefix(id).length();
        MatchSnapshot snapshot = new MatchSnapshot(id, sport,
                new LeagueRef(league.id().substring(prefixLength), league.name(), league.country()),
                kickoff,
                new TeamRef(homeTeam.id().substring(prefixLength), homeTeam.name()),
                new TeamRef(awayTeam.id().substring(prefixLength), awayTeam.name()),
                homeScore, awayScore, status, clock);
        return new Match(snapshot, lastEventAt);
    }

    /** Events carry league and team ids without the provider, but the tables need it. */
    private static String providerPrefix(String matchId) {
        return matchId.substring(0, matchId.indexOf(':') + 1);
    }
}
