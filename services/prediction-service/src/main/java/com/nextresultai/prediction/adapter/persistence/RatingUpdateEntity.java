package com.nextresultai.prediction.adapter.persistence;

import com.nextresultai.events.Sport;
import com.nextresultai.prediction.domain.RatingUpdate;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Database row of a rating update. It is only inserted, never read back as an entity. */
@Entity
@Table(name = "rating_updates")
class RatingUpdateEntity {

    @Id
    private String matchId;
    @Enumerated(EnumType.STRING)
    private Sport sport;
    private String leagueId;
    private String homeTeamId;
    private String awayTeamId;
    private int homeScore;
    private int awayScore;
    private double homeRatingBefore;
    private double awayRatingBefore;
    private double homeRatingChange;
    private Instant finishedAt;

    /** For JPA only. */
    protected RatingUpdateEntity() {
    }

    static RatingUpdateEntity fromDomain(RatingUpdate update) {
        RatingUpdateEntity entity = new RatingUpdateEntity();
        entity.matchId = update.matchId();
        entity.sport = update.sport();
        entity.leagueId = update.leagueId();
        entity.homeTeamId = update.homeTeamId();
        entity.awayTeamId = update.awayTeamId();
        entity.homeScore = update.homeScore();
        entity.awayScore = update.awayScore();
        entity.homeRatingBefore = update.homeRatingBefore();
        entity.awayRatingBefore = update.awayRatingBefore();
        entity.homeRatingChange = update.homeRatingChange();
        entity.finishedAt = update.finishedAt();
        return entity;
    }
}
