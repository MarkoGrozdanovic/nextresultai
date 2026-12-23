package com.nextresultai.prediction.adapter.persistence;

import com.nextresultai.events.Sport;
import com.nextresultai.prediction.domain.TeamRating;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Database row of a team rating, and its mapping to and from the domain model. */
@Entity
@Table(name = "team_ratings")
class TeamRatingEntity {

    @Id
    private String teamId;
    @Enumerated(EnumType.STRING)
    private Sport sport;
    private String name;
    private double rating;
    private int matchesPlayed;

    /** For JPA only. */
    protected TeamRatingEntity() {
    }

    static TeamRatingEntity fromDomain(TeamRating rating) {
        TeamRatingEntity entity = new TeamRatingEntity();
        entity.teamId = rating.teamId();
        entity.sport = rating.sport();
        entity.name = rating.name();
        entity.rating = rating.rating();
        entity.matchesPlayed = rating.matchesPlayed();
        return entity;
    }

    TeamRating toDomain() {
        return new TeamRating(teamId, sport, name, rating, matchesPlayed);
    }
}
