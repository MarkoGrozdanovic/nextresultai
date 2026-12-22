package com.nextresultai.prediction.adapter.persistence;

import com.nextresultai.events.Sport;
import com.nextresultai.prediction.application.port.RatingRepository;
import com.nextresultai.prediction.domain.RatingUpdate;
import com.nextresultai.prediction.domain.TeamRating;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import org.springframework.stereotype.Repository;

/** Stores the ratings and rating updates in PostgreSQL. */
@Repository
class JpaRatingRepository implements RatingRepository {

    private final EntityManager entityManager;

    JpaRatingRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public Optional<TeamRating> findForUpdate(String teamId) {
        return Optional.ofNullable(entityManager.find(
                        TeamRatingEntity.class, teamId, LockModeType.PESSIMISTIC_WRITE))
                .map(TeamRatingEntity::toDomain);
    }

    /** Merge inserts a new team or updates the loaded one. */
    @Override
    public void save(TeamRating rating) {
        entityManager.merge(TeamRatingEntity.fromDomain(rating));
    }

    @Override
    public boolean isApplied(String matchId) {
        return entityManager.find(RatingUpdateEntity.class, matchId) != null;
    }

    /** Persist, not merge: a second update of the same match fails on the primary key. */
    @Override
    public void add(RatingUpdate update) {
        entityManager.persist(RatingUpdateEntity.fromDomain(update));
    }

    /** Uses rating_updates_league_idx. The average of no rows is null. */
    @Override
    public OptionalDouble averageTotalPoints(String leagueId, int lastMatches) {
        Object average = entityManager.createNativeQuery("""
                        SELECT avg(home_score + away_score) FROM (
                            SELECT home_score, away_score FROM rating_updates
                            WHERE league_id = :league
                            ORDER BY finished_at DESC
                            LIMIT :limit) AS last_matches
                        """)
                .setParameter("league", leagueId)
                .setParameter("limit", lastMatches)
                .getSingleResult();
        return average == null
                ? OptionalDouble.empty()
                : OptionalDouble.of(((Number) average).doubleValue());
    }

    /**
     * Reads a list, not a stream. Without a transaction the result set is closed when the query
     * returns, before a stream would be read.
     */
    @Override
    public List<TeamRating> findTop(Sport sport, int limit) {
        return entityManager.createQuery("""
                        select r from TeamRatingEntity r
                        where :sport is null or r.sport = :sport
                        order by r.rating desc, r.teamId
                        """, TeamRatingEntity.class)
                .setParameter("sport", sport)
                .setMaxResults(limit)
                .getResultList().stream()
                .map(TeamRatingEntity::toDomain)
                .toList();
    }
}
