package com.nextresultai.match.adapter.persistence;

import com.nextresultai.events.Sport;
import com.nextresultai.match.application.port.MatchQueries;
import com.nextresultai.match.domain.Match;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** Reads the matches from PostgreSQL, without locks. */
@Repository
class PostgresMatchQueries implements MatchQueries {

    private final MatchJpaRepository jpa;

    PostgresMatchQueries(MatchJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public List<Match> findInPlay(Sport sport) {
        return toDomain(jpa.findInPlay(sport));
    }

    @Override
    public List<Match> findByKickoffBetween(
            Instant fromInclusive, Instant toExclusive, Sport sport) {
        return toDomain(jpa.findByKickoff(fromInclusive, toExclusive, sport));
    }

    @Override
    public Optional<Match> findById(String matchId) {
        return jpa.findById(matchId).map(MatchEntity::toDomain);
    }

    private static List<Match> toDomain(List<MatchEntity> entities) {
        return entities.stream().map(MatchEntity::toDomain).toList();
    }
}
