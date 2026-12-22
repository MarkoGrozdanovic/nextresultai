package com.nextresultai.prediction.application;

import com.nextresultai.events.MatchEvent;
import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.events.MatchStatus;
import com.nextresultai.events.TeamRef;
import com.nextresultai.prediction.application.port.PredictionRepository;
import com.nextresultai.prediction.application.port.RatingRepository;
import com.nextresultai.prediction.domain.ModelParameters;
import com.nextresultai.prediction.domain.Prediction;
import com.nextresultai.prediction.domain.RatingUpdate;
import com.nextresultai.prediction.domain.TeamRating;
import java.time.Clock;
import java.util.OptionalDouble;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Use case: learn from a match event.
 *
 * <ol>
 *   <li>The first event of a match, whatever its type, creates its prediction from the current
 *       ratings. Later events never change it, so a rescheduled match keeps its prediction.</li>
 *   <li>The first event with a final score updates the ratings of both teams. Repeated ones
 *       change nothing.</li>
 * </ol>
 *
 * <p>The prediction is made before the rating update, so a match first seen when it is already
 * over is still predicted from the ratings before it. The caller must provide the transaction.
 */
public class ProcessMatchEvent {

    private static final Logger log = LoggerFactory.getLogger(ProcessMatchEvent.class);

    private final PredictionRepository predictions;
    private final RatingRepository ratings;
    private final Clock clock;

    public ProcessMatchEvent(PredictionRepository predictions, RatingRepository ratings,
            Clock clock) {
        this.predictions = predictions;
        this.ratings = ratings;
        this.clock = clock;
    }

    public void apply(MatchEvent event) {
        MatchSnapshot match = event.match();
        boolean needsPrediction = !predictions.exists(match.matchId());
        boolean hasNewResult = hasFinalScore(match) && !ratings.isApplied(match.matchId());
        if (!needsPrediction && !hasNewResult) {
            return;
        }

        String prefix = providerPrefix(match.matchId());
        Teams teams = lockTeams(match, prefix);
        if (needsPrediction) {
            predictions.add(Prediction.create(match.matchId(), match.sport(), teams.home(),
                    teams.away(), averageTotalPoints(prefix, match), clock.instant()));
        }
        if (hasNewResult) {
            // If the same result is processed twice at once, the second insert fails on the unique
            // match id, and its retry then finds the update.
            RatingUpdate update = RatingUpdate.of(match.matchId(), prefix + match.league().id(),
                    teams.home(), teams.away(), match.homeScore(), match.awayScore(),
                    event.occurredAt());
            ratings.add(update);
            ratings.save(teams.home().afterMatch(update.homeRatingChange(), match.home().name()));
            ratings.save(teams.away().afterMatch(-update.homeRatingChange(), match.away().name()));
            log.debug("Updated the ratings after match {}: home {} by {}", match.matchId(),
                    update.homeTeamId(), update.homeRatingChange());
        }
    }

    /**
     * A finished match without a score cannot change the ratings. It is not an error, the score
     * may come with a later event.
     */
    private static boolean hasFinalScore(MatchSnapshot match) {
        return match.status() == MatchStatus.FINISHED && match.homeScore() != null;
    }

    /** Locks in the order of the ids, so two transactions cannot wait for each other. */
    private Teams lockTeams(MatchSnapshot match, String prefix) {
        String homeId = prefix + match.home().id();
        String awayId = prefix + match.away().id();
        if (homeId.compareTo(awayId) <= 0) {
            TeamRating home = rating(homeId, match, match.home());
            return new Teams(home, rating(awayId, match, match.away()));
        }
        TeamRating away = rating(awayId, match, match.away());
        return new Teams(rating(homeId, match, match.home()), away);
    }

    private TeamRating rating(String teamId, MatchSnapshot match, TeamRef team) {
        return ratings.findForUpdate(teamId)
                .orElseGet(() -> TeamRating.initial(teamId, match.sport(), team.name()));
    }

    private OptionalDouble averageTotalPoints(String prefix, MatchSnapshot match) {
        return switch (match.sport()) {
            case FOOTBALL -> OptionalDouble.empty();
            case BASKETBALL -> ratings.averageTotalPoints(
                    prefix + match.league().id(), ModelParameters.TOTAL_POINTS_WINDOW);
        };
    }

    /**
     * Returns the provider part of a match id with its colon, for example {@code "sim:"}. Events
     * carry league and team ids without it, so it makes them unique across providers.
     */
    static String providerPrefix(String matchId) {
        return matchId.substring(0, matchId.indexOf(':') + 1);
    }

    private record Teams(TeamRating home, TeamRating away) {
    }
}
