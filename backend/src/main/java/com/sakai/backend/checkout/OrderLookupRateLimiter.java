package com.sakai.backend.checkout;

import com.sakai.backend.common.exception.RateLimitException;
import java.time.Duration;
import java.time.Instant;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import org.springframework.stereotype.Service;

/**
 * In-memory sliding-window rate limiter for guest order lookup: at most 10
 * attempts per IP per 15 minutes. (Multi-instance would move this to Redis — see
 * docs/DECISIONS.md, same as the login limiter.)
 */
@Service
public class OrderLookupRateLimiter {

    private static final int MAX_ATTEMPTS = 10;
    private static final Duration WINDOW = Duration.ofMinutes(15);

    private final Map<String, Deque<Instant>> attemptsByIp = new ConcurrentHashMap<>();

    /** Records an attempt and throws {@link RateLimitException} (HTTP 429) once the window limit is exceeded. */
    public void check(String ip) {
        Deque<Instant> attempts = attemptsByIp.computeIfAbsent(key(ip), k -> new ConcurrentLinkedDeque<>());
        prune(attempts);
        if (attempts.size() >= MAX_ATTEMPTS) {
            throw new RateLimitException("Too many lookup attempts. Please try again later.");
        }
        attempts.addLast(Instant.now());
    }

    private void prune(Deque<Instant> attempts) {
        Instant cutoff = Instant.now().minus(WINDOW);
        Instant head;
        while ((head = attempts.peekFirst()) != null && head.isBefore(cutoff)) {
            attempts.pollFirst();
        }
    }

    private String key(String ip) {
        return ip == null ? "" : ip;
    }
}
