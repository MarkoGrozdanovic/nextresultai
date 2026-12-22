package com.nextresultai.prediction.adapter.web;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nextresultai.events.Sport;
import com.nextresultai.prediction.application.port.PredictionRepository;
import com.nextresultai.prediction.application.port.RatingRepository;
import com.nextresultai.prediction.domain.Forecast;
import com.nextresultai.prediction.domain.Prediction;
import com.nextresultai.prediction.domain.TeamRating;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(PredictionController.class)
class PredictionControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PredictionRepository predictions;

    @MockitoBean
    private RatingRepository ratings;

    @Test
    void returnsThePrediction() throws Exception {
        when(predictions.findById("sim:1")).thenReturn(Optional.of(new Prediction(
                "sim:1", Sport.FOOTBALL, 1520.5, 1480,
                new Forecast(0.5, 0.25, 0.25, 1.75, 0.95, 1, 0),
                "elo-poisson-v1", Instant.parse("2026-12-19T13:00:00Z"))));

        mvc.perform(get("/api/predictions/sim:1"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {
                          "matchId": "sim:1",
                          "sport": "FOOTBALL",
                          "probabilities": {"homeWin": 0.5, "draw": 0.25, "awayWin": 0.25},
                          "expectedScore": {"home": 1.75, "away": 0.95},
                          "mostLikelyScore": {"home": 1, "away": 0},
                          "ratings": {"home": 1520.5, "away": 1480.0},
                          "modelVersion": "elo-poisson-v1",
                          "createdAt": "2026-12-19T13:00:00Z"
                        }
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void anUnknownMatchIsAProblem() throws Exception {
        when(predictions.findById("sim:404")).thenReturn(Optional.empty());

        mvc.perform(get("/api/predictions/sim:404"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail")
                        .value("There is no prediction for the match sim:404"));
    }

    @Test
    void ratingsReturnTheTopTeamsOfASport() throws Exception {
        when(ratings.findTop(Sport.BASKETBALL, 2)).thenReturn(List.of(
                new TeamRating("sim:1", Sport.BASKETBALL, "Lakers", 1560, 4),
                new TeamRating("sim:2", Sport.BASKETBALL, "Celtics", 1510, 3)));

        mvc.perform(get("/api/ratings").param("sport", "BASKETBALL").param("limit", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].teamId").value("sim:1"))
                .andExpect(jsonPath("$[0].name").value("Lakers"))
                .andExpect(jsonPath("$[0].sport").value("BASKETBALL"))
                .andExpect(jsonPath("$[0].rating").value(1560.0))
                .andExpect(jsonPath("$[0].matchesPlayed").value(4))
                .andExpect(jsonPath("$[1].teamId").value("sim:2"));
    }

    @Test
    void ratingsShowTwentyTeamsOfAllSportsByDefault() throws Exception {
        mvc.perform(get("/api/ratings")).andExpect(status().isOk());

        verify(ratings).findTop(null, 20);
    }

    @ParameterizedTest
    @CsvSource({"sport, CHESS", "limit, 0", "limit, 101", "limit, many"})
    void invalidParametersAreAProblem(String name, String value) throws Exception {
        mvc.perform(get("/api/ratings").param(name, value))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value(containsString(name)));
    }
}
