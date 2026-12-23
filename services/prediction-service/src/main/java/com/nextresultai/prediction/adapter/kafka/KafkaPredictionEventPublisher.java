package com.nextresultai.prediction.adapter.kafka;

import com.nextresultai.events.EventJson;
import com.nextresultai.events.PredictionEvent;
import com.nextresultai.events.Topics;
import com.nextresultai.prediction.application.port.PredictionEventPublisher;
import com.nextresultai.prediction.domain.Forecast;
import com.nextresultai.prediction.domain.PredictionSnapshot;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/** Sends live predictions to Kafka as JSON, with the match id as the key. */
@Component
class KafkaPredictionEventPublisher implements PredictionEventPublisher {

    private final KafkaTemplate<String, String> kafka;

    KafkaPredictionEventPublisher(KafkaTemplate<String, String> kafka) {
        this.kafka = kafka;
    }

    /** Waits for the broker, at the longest until the delivery timeout of the producer. */
    @Override
    public void publish(PredictionSnapshot snapshot) {
        String json = EventJson.predictionToJson(toEvent(snapshot));
        kafka.send(Topics.PREDICTION_EVENTS, snapshot.matchId(), json).join();
    }

    private static PredictionEvent toEvent(PredictionSnapshot snapshot) {
        Forecast forecast = snapshot.forecast();
        return new PredictionEvent(PredictionEvent.CURRENT_VERSION, snapshot.matchId(),
                snapshot.occurredAt(), snapshot.trigger(),
                forecast.homeWin(), forecast.draw(), forecast.awayWin(),
                forecast.expectedHomeScore(), forecast.expectedAwayScore(),
                forecast.likelyHomeScore(), forecast.likelyAwayScore());
    }
}
