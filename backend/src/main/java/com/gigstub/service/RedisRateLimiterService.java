package com.gigstub.service;

import com.gigstub.config.GigStubProperties;
import com.gigstub.exception.RateLimitExceededException;
import java.util.List;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

@Service
public class RedisRateLimiterService {

    private static final long WINDOW_MS = 60_000L;

    // Sliding-window log in a Redis ZSET: prunes entries older than 60s, checks count < limit,
    // and records the current request atomically. Returns {allowed (1|0), retryAfterSeconds}.
    private static final DefaultRedisScript<List> SLIDING_WINDOW_SCRIPT = new DefaultRedisScript<>("""
            local key = KEYS[1]
            local now = tonumber(ARGV[1])
            local window = tonumber(ARGV[2])
            local limit = tonumber(ARGV[3])
            local member = ARGV[4]

            redis.call('ZREMRANGEBYSCORE', key, 0, now - window)
            local count = redis.call('ZCARD', key)
            if count >= limit then
                local oldest = redis.call('ZRANGE', key, 0, 0, 'WITHSCORES')
                local retryMs = 1000
                if oldest[2] then
                    retryMs = math.max(1000, window - (now - tonumber(oldest[2])))
                end
                return {0, math.ceil(retryMs / 1000)}
            end

            redis.call('ZADD', key, now, member)
            redis.call('PEXPIRE', key, window)
            return {1, 0}
            """, List.class);

    private final StringRedisTemplate redisTemplate;
    private final GigStubProperties properties;

    public RedisRateLimiterService(StringRedisTemplate redisTemplate, GigStubProperties properties) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
    }

    public void checkHoldLimit(UUID userId) {
        enforce("hold", userId, properties.getRateLimit().getHoldPerMin());
    }

    public void checkBookingLimit(UUID userId) {
        enforce("book", userId, properties.getRateLimit().getBookPerMin());
    }

    private void enforce(String scope, UUID userId, int limitPerMinute) {
        String key = "ratelimit:" + scope + ":" + userId;
        long now = System.currentTimeMillis();
        String member = now + ":" + UUID.randomUUID();

        @SuppressWarnings("unchecked")
        List<Long> result = redisTemplate.execute(
                SLIDING_WINDOW_SCRIPT,
                List.of(key),
                String.valueOf(now),
                String.valueOf(WINDOW_MS),
                String.valueOf(limitPerMinute),
                member);

        if (result != null && !result.isEmpty() && result.get(0) == 0L) {
            long retryAfter = result.size() > 1 ? result.get(1) : 60L;
            throw new RateLimitExceededException(
                    "Too many " + scope + " requests. Try again in " + retryAfter + "s.",
                    retryAfter);
        }
    }
}
