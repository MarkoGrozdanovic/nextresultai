package com.nextresultai.prediction.adapter.persistence;

import com.nextresultai.events.MatchEventType;
import com.nextresultai.prediction.domain.Forecast;
import com.nextresultai.prediction.domain.PredictionSnapshot;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Database row of a prediction snapshot, and its mapping to and from the domain model. */
@Entity
@Table(name = "prediction_snapshots")
class PredictionSnapshotEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String matchId;
    private Instant occurredAt;
    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_type")
    private MatchEventType trigger;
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

    /** For JPA only. */
    protected PredictionSnapshotEntity() {
    }

    static PredictionSnapshotEntity fromDomain(PredictionSnapshot snapshot) {
        Forecast forecast = snapshot.forecast();
        PredictionSnapshotEntity entity = new PredictionSnapshotEntity();
        entity.matchId = snapshot.matchId();
        entity.occurredAt = snapshot.occurredAt();
        entity.trigger = snapshot.trigger();
        entity.homeWin = forecast.homeWin();
        entity.draw = forecast.draw();
        entity.awayWin = forecast.awayWin();
        entity.expectedHomeScore = forecast.expectedHomeScore();
        entity.expectedAwayScore = forecast.expectedAwayScore();
        entity.likelyHomeScore = forecast.likelyHomeScore();
        entity.likelyAwayScore = forecast.likelyAwayScore();
        return entity;
    }

    PredictionSnapshot toDomain() {
        return new PredictionSnapshot(matchId, occurredAt, trigger,
                new Forecast(homeWin, draw, awayWin, expectedHomeScore, expectedAwayScore,
                        likelyHomeScore, likelyAwayScore));
    }
}
