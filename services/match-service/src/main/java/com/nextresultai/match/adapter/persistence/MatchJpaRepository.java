package com.nextresultai.match.adapter.persistence;

import com.nextresultai.events.Sport;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface MatchJpaRepository extends JpaRepository<MatchEntity, String> {

    /** Locks the row, so two transactions cannot update the same match at once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<MatchEntity> findWithLockById(String id);

    /** Loads the league and the teams too, so the match can be mapped without a transaction. */
    @Override
    @EntityGraph(attributePaths = {"league", "homeTeam", "awayTeam"})
    Optional<MatchEntity> findById(String id);

    // The status values are literals, not parameters, so that matches_live_idx can be used.
    @Query("""
            select m from MatchEntity m
            join fetch m.league l join fetch m.homeTeam join fetch m.awayTeam
            where m.status in (LIVE, HALFTIME) and (:sport is null or m.sport = :sport)
            order by l.country, l.name, l.id, m.kickoff, m.id
            """)
    List<MatchEntity> findInPlay(Sport sport);

    @Query("""
            select m from MatchEntity m
            join fetch m.league join fetch m.homeTeam join fetch m.awayTeam
            where m.kickoff >= :from and m.kickoff < :to and (:sport is null or m.sport = :sport)
            order by m.kickoff, m.id
            """)
    List<MatchEntity> findByKickoff(Instant from, Instant to, Sport sport);
}
