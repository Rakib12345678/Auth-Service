package com.rocky.auth.features.ratelimit.infrastructure.outbound;

import com.rocky.auth.features.ratelimit.domain.port.outbound.RateLimiter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Outbound adapter — Redis-based rate limiter.
 * Implements the RateLimiter outbound port.
 */
@Component
@RequiredArgsConstructor
public class RedisRateLimiter implements RateLimiter {

    private static final String KEY_PREFIX = "ratelimit:";

    private final RedisTemplate<String, String> redisTemplate;

    public boolean isAllowed(String namespace, String key, int maxRequests, Duration window) {
        String redisKey = KEY_PREFIX + namespace + ":" + key;
        Long count = redisTemplate.opsForValue().increment(redisKey);
        if (count != null && count == 1) {
            redisTemplate.expire(redisKey, window);
        }
        return count != null && count <= maxRequests;
    }

    public long getTtlSeconds(String namespace, String key) {
        String redisKey = KEY_PREFIX + namespace + ":" + key;
        Long ttl = redisTemplate.getExpire(redisKey);
        return ttl != null && ttl > 0 ? ttl : 0;
    }

    public void reset(String namespace, String key) {
        String redisKey = KEY_PREFIX + namespace + ":" + key;
        redisTemplate.delete(redisKey);
    }
}