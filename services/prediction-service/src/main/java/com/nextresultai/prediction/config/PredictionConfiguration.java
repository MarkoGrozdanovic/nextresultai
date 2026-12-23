package com.nextresultai.prediction.config;

import com.nextresultai.prediction.application.ProcessMatchEvent;
import com.nextresultai.prediction.application.TrackLivePrediction;
import com.nextresultai.prediction.application.port.PredictionEventPublisher;
import com.nextresultai.prediction.application.port.PredictionRepository;
import com.nextresultai.prediction.application.port.PredictionSnapshotRepository;
import com.nextresultai.prediction.application.port.RatingRepository;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Creates the application objects, which do not know Spring. */
@Configuration(proxyBeanMethods = false)
class PredictionConfiguration {

    @Bean
    ProcessMatchEvent processMatchEvent(PredictionRepository predictions,
            RatingRepository ratings, TrackLivePrediction livePrediction, Clock clock) {
        return new ProcessMatchEvent(predictions, ratings, livePrediction, clock);
    }

    @Bean
    TrackLivePrediction trackLivePrediction(
            PredictionSnapshotRepository snapshots, PredictionEventPublisher publisher) {
        return new TrackLivePrediction(snapshots, publisher);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
