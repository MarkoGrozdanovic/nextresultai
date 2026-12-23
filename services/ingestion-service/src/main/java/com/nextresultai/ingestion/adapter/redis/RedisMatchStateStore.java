package com.nextresultai.ingestion.adapter.redis;

import com.nextresultai.events.EventJson;
import com.nextresultai.events.MatchSnapshot;
import com.nextresultai.ingestion.application.port.MatchStateStore;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Keeps the match state in Redis: one JSON value per match, one set with the live ids and
 * the progress of the catch-up.
 */
@Component
class RedisMatchStateStore implements MatchStateStore {

    static final String MATCH_KEY_PREFIX = "ingest:match:";
    static final String LIVE_MATCHES_KEY = "ingest:live-matches";
    static final String CAUGHT_UP_UNTIL_KEY = "ingest:caught-up-until";
    static final Duration MATCH_TTL = Duration.ofDays(2);

    private final StringRedisTemplate redis;

    RedisMatchStateStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public Optional<MatchSnapshot> findSnapshot(String matchId) {
        return Optional.ofNullable(redis.opsForValue().get(MATCH_KEY_PREFIX + matchId))
                .map(EventJson::snapshotFromJson);
    }

    @Override
    public void saveSnapshot(MatchSnapshot snapshot) {
        redis.opsForValue().set(MATCH_KEY_PREFIX + snapshot.matchId(),
                EventJson.snapshotToJson(snapshot), MATCH_TTL);
    }

    @Override
    public Set<String> findLiveMatchIds() {
        return redis.opsForSet().members(LIVE_MATCHES_KEY);
    }

    @Override
    public void addLiveMatch(String matchId) {
        redis.opsForSet().add(LIVE_MATCHES_KEY, matchId);
    }

    @Override
    public void removeLiveMatch(String matchId) {
        redis.opsForSet().remove(LIVE_MATCHES_KEY, matchId);
    }

    @Override
    public Optional<Instant> findCaughtUpUntil() {
        return Optional.ofNullable(redis.opsForValue().get(CAUGHT_UP_UNTIL_KEY))
                .map(Instant::parse);
    }

    /** Never expires, because it is needed most after a long outage. */
    @Override
    public void saveCaughtUpUntil(Instant time) {
        redis.opsForValue().set(CAUGHT_UP_UNTIL_KEY, time.toString());
    }
}
