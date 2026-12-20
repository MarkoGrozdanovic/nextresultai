package com.nextresultai.match.adapter.redis;

import com.nextresultai.events.EventJson;
import com.nextresultai.events.Sport;
import com.nextresultai.match.application.port.MatchCache;
import com.nextresultai.match.application.port.MatchQueries;
import com.nextresultai.match.domain.Match;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Keeps single matches and the live lists in Redis for a few seconds, in front of PostgreSQL.
 *
 * <p>It caches the stored state, not the API response. Whether a match is stale is still decided
 * at every read, so the cache cannot hide it.
 *
 * <p>Redis is optional: if it fails, every read goes to PostgreSQL.
 */
@Component
@Primary
class CachedMatchQueries implements MatchQueries, MatchCache {

    static final String MATCH_KEY_PREFIX = "match:one:";
    static final String LIVE_KEY_PREFIX = "match:live:";

    /** Longest time that an outdated match can be shown. Reads never extend it. */
    static final Duration TTL = Duration.ofSeconds(3);

    private static final Logger log = LoggerFactory.getLogger(CachedMatchQueries.class);
    private static final TypeReference<List<CachedMatch>> CACHED_MATCHES = new TypeReference<>() {
    };

    private final MatchQueries database;
    private final StringRedisTemplate redis;
    private final JsonMapper json;

    CachedMatchQueries(@Qualifier("postgresMatchQueries") MatchQueries database,
            StringRedisTemplate redis, JsonMapper json) {
        this.database = database;
        this.redis = redis;
        this.json = json;
    }

    /** Expires only by time. With many live matches, evicting it would leave no cache hits. */
    @Override
    public List<Match> findInPlay(Sport sport) {
        return cached(LIVE_KEY_PREFIX + (sport == null ? "ALL" : sport),
                () -> database.findInPlay(sport));
    }

    /** Not cached: there are too many combinations of day, time zone and sport. */
    @Override
    public List<Match> findByKickoffBetween(
            Instant fromInclusive, Instant toExclusive, Sport sport) {
        return database.findByKickoffBetween(fromInclusive, toExclusive, sport);
    }

    @Override
    public Optional<Match> findById(String matchId) {
        return cached(MATCH_KEY_PREFIX + matchId,
                () -> database.findById(matchId).stream().toList()).stream().findFirst();
    }

    @Override
    public void evictAfterCommit(String matchId) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                evict(matchId);
            }
        });
    }

    private void evict(String matchId) {
        try {
            redis.delete(MATCH_KEY_PREFIX + matchId);
        } catch (RuntimeException e) {
            // Throwing would make Kafka deliver the event again, although the match is stored.
            log.warn("Could not evict match {}, it expires within {}: {}",
                    matchId, TTL, e.toString());
        }
    }

    private List<Match> cached(String key, Supplier<List<Match>> query) {
        try {
            String value = redis.opsForValue().get(key);
            if (value != null) {
                return fromJson(value);
            }
        } catch (RuntimeException e) {
            log.warn("Could not read {} from the cache: {}", key, e.toString());
            return query.get();
        }
        List<Match> matches = query.get();
        // Without this check, requests for unknown ids could fill Redis.
        if (!matches.isEmpty()) {
            save(key, matches);
        }
        return matches;
    }

    private void save(String key, List<Match> matches) {
        try {
            redis.opsForValue().set(key, toJson(matches), TTL);
        } catch (RuntimeException e) {
            log.warn("Could not write {} to the cache: {}", key, e.toString());
        }
    }

    private String toJson(List<Match> matches) {
        return json.writeValueAsString(matches.stream().map(CachedMatch::from).toList());
    }

    private List<Match> fromJson(String value) {
        return json.readValue(value, CACHED_MATCHES).stream().map(CachedMatch::toDomain).toList();
    }

    /** The snapshot is a JSON text of its own, because only {@link EventJson} may write it. */
    private record CachedMatch(String snapshot, Instant lastEventAt) {

        static CachedMatch from(Match match) {
            return new CachedMatch(
                    EventJson.snapshotToJson(match.snapshot()), match.lastEventAt());
        }

        Match toDomain() {
            return new Match(EventJson.snapshotFromJson(snapshot), lastEventAt);
        }
    }
}
