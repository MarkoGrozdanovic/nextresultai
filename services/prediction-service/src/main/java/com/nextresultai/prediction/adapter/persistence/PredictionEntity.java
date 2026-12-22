package com.nextresultai.prediction.adapter.persistence;

import com.nextresultai.events.Sport;
import com.nextresultai.prediction.domain.Forecast;
import com.nextresultai.prediction.domain.Prediction;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Database row of a prediction, and its mapping to and from the domain model. */
@Entity
@Table(name = "predictions")
class PredictionEntity {

    @Id
    private String matchId;
    @Enumerated(EnumType.STRING)
    private Sport sport;
    private double homeRating;
    private double awayRating;
    @Column(name = "home_win_probability")
    private double homeWin;
    @Column(name = "draw_probability")
    private double draw;
    @Column(name = "away_win_probability")
    private double awayWin;
    private double expectedHomeScore;
    private double expectedAwayScore;
    @Column(name = "most_likely_home_score")
    private int likelyHomeScore;
    @Column(name = "most_likely_away_score")
    private int likelyAwayScore;
    private String modelVersion;
    private Instant createdAt;

    /** For JPA only. */
    protected PredictionEntity() {
    }

    static PredictionEntity fromDomain(Prediction prediction) {
        Forecast forecast = prediction.forecast();
        PredictionEntity entity = new PredictionEntity();
        entity.matchId = prediction.matchId();
        entity.sport = prediction.sport();
        entity.homeRating = prediction.homeRating();
        entity.awayRating = prediction.awayRating();
        entity.homeWin = forecast.homeWin();
        entity.draw = forecast.draw();
        entity.awayWin = forecast.awayWin();
        entity.expectedHomeScore = forecast.expectedHomeScore();
        entity.expectedAwayScore = forecast.expectedAwayScore();
        entity.likelyHomeScore = forecast.likelyHomeScore();
        entity.likelyAwayScore = forecast.likelyAwayScore();
        entity.modelVersion = prediction.modelVersion();
        entity.createdAt = prediction.createdAt();
        return entity;
    }

    Prediction toDomain() {
        return new Prediction(matchId, sport, homeRating, awayRating,
                new Forecast(homeWin, draw, awayWin, expectedHomeScore, expectedAwayScore,
                        likelyHomeScore, likelyAwayScore),
                modelVersion, createdAt);
    }
}
