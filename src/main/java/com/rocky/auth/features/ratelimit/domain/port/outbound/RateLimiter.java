package com.rocky.auth.features.ratelimit.domain.port.outbound;

import java.time.Duration;

/**
 * Outbound port — domain defines what rate limiting capability it needs.
 * Infrastructure layer provides Redis implementation.
 */
public interface RateLimiter {

    boolean isAllowed(String namespace, String key, int maxRequests, Duration window);

    long getTtlSeconds(String namespace, String key);

    void reset(String namespace, String key);
}