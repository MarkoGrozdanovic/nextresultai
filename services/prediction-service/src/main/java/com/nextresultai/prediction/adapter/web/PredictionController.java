package com.nextresultai.prediction.adapter.web;

import com.nextresultai.events.MatchEventType;
import com.nextresultai.events.Sport;
import com.nextresultai.prediction.application.port.PredictionRepository;
import com.nextresultai.prediction.application.port.PredictionSnapshotRepository;
import com.nextresultai.prediction.application.port.RatingRepository;
import com.nextresultai.prediction.domain.Forecast;
import com.nextresultai.prediction.domain.Prediction;
import com.nextresultai.prediction.domain.PredictionSnapshot;
import com.nextresultai.prediction.domain.TeamRating;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Read access to the predictions and the team ratings. */
@RestController
@RequestMapping(path = "/api", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Predictions", description = "Predicted results from Elo ratings. Information only.")
class PredictionController {

    static final int MAX_LIMIT = 100;
    static final int MAX_MATCH_IDS = 100;

    private final PredictionRepository predictions;
    private final PredictionSnapshotRepository snapshots;
    private final RatingRepository ratings;

    PredictionController(PredictionRepository predictions, PredictionSnapshotRepository snapshots,
            RatingRepository ratings) {
        this.predictions = predictions;
        this.snapshots = snapshots;
        this.ratings = ratings;
    }

    @GetMapping("/predictions")
    @Operation(summary = "The latest prediction of several matches, in the order of the ids",
            description = "The live prediction if there is one, otherwise the pre-match one. "
                    + "Unknown ids are left out.")
    @ApiResponse(responseCode = "200")
    @ApiResponse(responseCode = "400", description = "No ids or too many", content = @Content(
            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    List<LatestPredictionResponse> latestPredictions(
            @Parameter(description = "Up to " + MAX_MATCH_IDS + " ids, separated by commas",
                    example = "sim:7,sim:8")
            @RequestParam List<String> matchIds) {
        if (matchIds.size() > MAX_MATCH_IDS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "'matchIds' must have at most "
                    + MAX_MATCH_IDS + " ids, but had " + matchIds.size());
        }
        Set<String> ids = new LinkedHashSet<>(matchIds);
        Map<String, Prediction> preMatch = predictions.findAll(ids).stream()
                .collect(Collectors.toMap(Prediction::matchId, Function.identity()));
        Map<String, PredictionSnapshot> live = snapshots.findLatestOfEach(ids).stream()
                .collect(Collectors.toMap(PredictionSnapshot::matchId, Function.identity()));
        return ids.stream()
                .filter(preMatch::containsKey)
                .map(id -> live.containsKey(id)
                        ? LatestPredictionResponse.from(live.get(id))
                        : LatestPredictionResponse.from(preMatch.get(id)))
                .toList();
    }

    @GetMapping("/predictions/{matchId}")
    @Operation(summary = "The pre-match prediction and the latest live one")
    @ApiResponse(responseCode = "200")
    @ApiResponse(responseCode = "404", description = "Unknown match", content = @Content(
            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    PredictionResponse prediction(
            @Parameter(description = "Id with the provider", example = "sim:7")
            @PathVariable String matchId) {
        Prediction preMatch = findPrediction(matchId);
        LivePredictionResponse live = snapshots.findLatest(matchId)
                .map(LivePredictionResponse::from)
                .orElse(null);
        return PredictionResponse.from(preMatch, live);
    }

    @GetMapping("/predictions/{matchId}/timeline")
    @Operation(summary = "All live predictions of one match, oldest first",
            description = "Empty before the match starts.")
    @ApiResponse(responseCode = "200")
    @ApiResponse(responseCode = "404", description = "Unknown match", content = @Content(
            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    List<LivePredictionResponse> timeline(
            @Parameter(description = "Id with the provider", example = "sim:7")
            @PathVariable String matchId) {
        findPrediction(matchId);
        return snapshots.findTimeline(matchId).stream().map(LivePredictionResponse::from).toList();
    }

    private Prediction findPrediction(String matchId) {
        return predictions.findById(matchId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "There is no prediction for the match " + matchId));
    }

    @GetMapping("/ratings")
    @Operation(summary = "The highest rated teams, best first")
    @ApiResponse(responseCode = "200")
    @ApiResponse(responseCode = "400", description = "Invalid sport or limit", content = @Content(
            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    List<RatingResponse> ratings(
            @Parameter(description = "All sports if missing")
            @RequestParam(required = false) Sport sport,
            @Parameter(description = "Number of teams, from 1 to " + MAX_LIMIT)
            @RequestParam(defaultValue = "20") int limit) {
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "'limit' must be between 1 and " + MAX_LIMIT + ", but was " + limit);
        }
        return ratings.findTop(sport, limit).stream().map(RatingResponse::from).toList();
    }

    /** In basketball, {@code draw} is always 0. */
    record Probabilities(double homeWin, double draw, double awayWin) {

        static Probabilities from(Forecast forecast) {
            return new Probabilities(forecast.homeWin(), forecast.draw(), forecast.awayWin());
        }
    }

    /** Average goals or points at the end of the match. */
    record ExpectedScore(double home, double away) {

        static ExpectedScore from(Forecast forecast) {
            return new ExpectedScore(forecast.expectedHomeScore(), forecast.expectedAwayScore());
        }
    }

    /** The most likely final score. */
    record Score(int home, int away) {

        static Score from(Forecast forecast) {
            return new Score(forecast.likelyHomeScore(), forecast.likelyAwayScore());
        }
    }

    /**
     * The pre-match prediction as the API shows it, which never changes, and the latest live one.
     *
     * @param ratings ratings of both teams when the prediction was made
     * @param live    latest live prediction, or {@code null} before the match starts
     */
    record PredictionResponse(
            String matchId,
            Sport sport,
            Probabilities probabilities,
            ExpectedScore expectedScore,
            Score mostLikelyScore,
            Ratings ratings,
            String modelVersion,
            Instant createdAt,
            LivePredictionResponse live) {

        record Ratings(double home, double away) {
        }

        static PredictionResponse from(Prediction prediction, LivePredictionResponse live) {
            Forecast forecast = prediction.forecast();
            return new PredictionResponse(
                    prediction.matchId(),
                    prediction.sport(),
                    Probabilities.from(forecast),
                    ExpectedScore.from(forecast),
                    Score.from(forecast),
                    new Ratings(prediction.homeRating(), prediction.awayRating()),
                    prediction.modelVersion(),
                    prediction.createdAt(),
                    live);
        }
    }

    /**
     * A live prediction as the API shows it.
     *
     * @param occurredAt time of the match event that caused it
     * @param trigger    type of the match event that caused it
     */
    record LivePredictionResponse(
            Instant occurredAt,
            MatchEventType trigger,
            Probabilities probabilities,
            ExpectedScore expectedScore,
            Score mostLikelyScore) {

        static LivePredictionResponse from(PredictionSnapshot snapshot) {
            Forecast forecast = snapshot.forecast();
            return new LivePredictionResponse(snapshot.occurredAt(), snapshot.trigger(),
                    Probabilities.from(forecast), ExpectedScore.from(forecast),
                    Score.from(forecast));
        }
    }

    /**
     * The prediction to show for a match right now.
     *
     * @param occurredAt time of the match event behind a live prediction, or {@code null} for the
     *                   pre-match one
     */
    record LatestPredictionResponse(
            String matchId,
            Instant occurredAt,
            Probabilities probabilities,
            ExpectedScore expectedScore,
            Score mostLikelyScore) {

        static LatestPredictionResponse from(Prediction preMatch) {
            return from(preMatch.matchId(), null, preMatch.forecast());
        }

        static LatestPredictionResponse from(PredictionSnapshot live) {
            return from(live.matchId(), live.occurredAt(), live.forecast());
        }

        private static LatestPredictionResponse from(
                String matchId, Instant occurredAt, Forecast forecast) {
            return new LatestPredictionResponse(matchId, occurredAt, Probabilities.from(forecast),
                    ExpectedScore.from(forecast), Score.from(forecast));
        }
    }

    /** A team rating. The id starts with the provider, as in the match service. */
    record RatingResponse(
            String teamId, String name, Sport sport, double rating, int matchesPlayed) {

        static RatingResponse from(TeamRating rating) {
            return new RatingResponse(rating.teamId(), rating.name(), rating.sport(),
                    rating.rating(), rating.matchesPlayed());
        }
    }
}
