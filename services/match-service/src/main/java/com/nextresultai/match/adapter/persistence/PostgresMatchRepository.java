package com.nextresultai.match.adapter.persistence;

import com.nextresultai.match.application.port.MatchRepository;
import com.nextresultai.match.domain.Match;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** Stores the matches in PostgreSQL. */
@Repository
class PostgresMatchRepository implements MatchRepository {

    private final MatchJpaRepository jpa;

    PostgresMatchRepository(MatchJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<Match> findForUpdate(String matchId) {
        return jpa.findWithLockById(matchId).map(MatchEntity::toDomain);
    }

    /** The id is always set, so Spring Data merges: it inserts a new row or updates the old one. */
    @Override
    public void save(Match match) {
        jpa.save(MatchEntity.fromDomain(match));
    }
}
