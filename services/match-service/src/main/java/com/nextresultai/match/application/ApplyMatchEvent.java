package com.nextresultai.match.application;

import com.nextresultai.events.MatchEvent;
import com.nextresultai.match.application.port.MatchRepository;
import com.nextresultai.match.domain.Match;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Use case: bring the stored match up to date with an event.
 *
 * <p>The caller must provide the transaction.
 */
public class ApplyMatchEvent {

    private static final Logger log = LoggerFactory.getLogger(ApplyMatchEvent.class);

    private final MatchRepository matches;

    public ApplyMatchEvent(MatchRepository matches) {
        this.matches = matches;
    }

    public void apply(MatchEvent event) {
        Optional<Match> stored = matches.findForUpdate(event.match().matchId());
        if (stored.isEmpty()) {
            matches.save(Match.from(event));
            return;
        }
        Match updated = stored.get().apply(event);
        if (updated.equals(stored.get())) {
            log.debug("Ignored {} of match {}: not newer than the stored state",
                    event.type(), updated.id());
            return;
        }
        matches.save(updated);
    }
}
