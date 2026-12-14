package com.skillbridge.web.security;

import com.skillbridge.web.config.RateLimitProperties;

import java.time.Clock;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight, bounded in-memory fixed-window rate limiter protecting public authentication
 * endpoints against brute-force login stuffing, registration floods, and PBKDF2 CPU exhaustion.
 *
 * <p>Keys exclusively by endpoint action and normalized client IP address so limits never disclose
 * whether a specific email address is registered.</p>
 */
public class AuthRateLimitService {

    public enum AuthEndpoint {
        LOGIN,
        REGISTER
    }

    public record RateLimitDecision(
            boolean allowed,
            int limit,
            int remaining,
            long retryAfterSeconds
    ) {
    }

    private record WindowBucket(long windowStartMillis, int count, long expiresAtMillis) {
    }

    private final RateLimitProperties properties;
    private final Clock clock;
    private final ConcurrentHashMap<String, WindowBucket> buckets = new ConcurrentHashMap<>();

    public AuthRateLimitService(RateLimitProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public boolean isEnabled() {
        return properties.isEnabled();
    }

    public RateLimitDecision tryConsume(AuthEndpoint endpoint, String clientKey) {
        int limit = endpoint == AuthEndpoint.LOGIN
                ? properties.getLoginMaxRequests()
                : properties.getRegisterMaxRequests();
        long windowSeconds = endpoint == AuthEndpoint.LOGIN
                ? properties.getLoginWindowSeconds()
                : properties.getRegisterWindowSeconds();
        if (!properties.isEnabled()) {
            return new RateLimitDecision(true, limit, limit, 0L);
        }

        long now = clock.millis();
        long windowMillis = windowSeconds * 1000L;
        String safeIp = (clientKey == null || clientKey.isBlank()) ? "unknown" : clientKey.trim();
        String bucketKey = endpoint.name() + ":" + safeIp;

        if (buckets.size() >= properties.getMaxTrackedKeys() && !buckets.containsKey(bucketKey)) {
            pruneExpiredOrOldest(now);
        }

        final int[] countHolder = new int[1];
        final long[] retryHolder = new long[1];
        buckets.compute(bucketKey, (k, existing) -> {
            if (existing == null || now - existing.windowStartMillis() >= windowMillis) {
                countHolder[0] = 1;
                retryHolder[0] = 0L;
                return new WindowBucket(now, 1, now + windowMillis);
            }
            int next = existing.count() + 1;
            countHolder[0] = next;
            if (next > limit) {
                long remainingMs = Math.max(1L, windowMillis - (now - existing.windowStartMillis()));
                retryHolder[0] = (remainingMs + 999L) / 1000L;
            } else {
                retryHolder[0] = 0L;
            }
            return new WindowBucket(existing.windowStartMillis(), next, existing.windowStartMillis() + windowMillis);
        });

        int count = countHolder[0];
        if (count > limit) {
            return new RateLimitDecision(false, limit, 0, Math.max(1L, retryHolder[0]));
        }
        return new RateLimitDecision(true, limit, Math.max(0, limit - count), 0L);
    }

    private void pruneExpiredOrOldest(long now) {
        Iterator<Map.Entry<String, WindowBucket>> it = buckets.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, WindowBucket> entry = it.next();
            if (entry.getValue().expiresAtMillis() <= now) {
                it.remove();
            }
        }
        if (buckets.size() >= properties.getMaxTrackedKeys()) {
            Iterator<String> keyIt = buckets.keySet().iterator();
            int removed = 0;
            int targetToDrop = Math.max(1, properties.getMaxTrackedKeys() / 10);
            while (keyIt.hasNext() && removed < targetToDrop) {
                keyIt.next();
                keyIt.remove();
                removed++;
            }
        }
    }
}
