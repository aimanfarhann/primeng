package com.sakai.backend.auth;

import com.sakai.backend.common.exception.RateLimitException;
import java.time.Duration;
import java.time.Instant;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import org.springframework.stereotype.Service;

/**
 * In-memory sliding-window login rate limiter: at most 5 failed attempts per
 * email per 15 minutes. (For a multi-instance deployment this would move to a
 * shared store such as Redis — see docs/DECISIONS.md.)
 */
@Service
public class LoginAttemptService {

    private static final int MAX_ATTEMPTS = 5;
    private static final Duration WINDOW = Duration.ofMinutes(15);

    private final Map<String, Deque<Instant>> failuresByEmail = new ConcurrentHashMap<>();

    public void assertNotBlocked(String email) {
        Deque<Instant> attempts = failuresByEmail.get(key(email));
        if (attempts == null) {
            return;
        }
        prune(attempts);
        if (attempts.size() >= MAX_ATTEMPTS) {
            throw new RateLimitException("Too many failed login attempts. Please try again later.");
        }
    }

    public void recordFailure(String email) {
        failuresByEmail.computeIfAbsent(key(email), k -> new ConcurrentLinkedDeque<>()).addLast(Instant.now());
    }

    public void recordSuccess(String email) {
        failuresByEmail.remove(key(email));
    }

    private void prune(Deque<Instant> attempts) {
        Instant cutoff = Instant.now().minus(WINDOW);
        Instant head;
        while ((head = attempts.peekFirst()) != null && head.isBefore(cutoff)) {
            attempts.pollFirst();
        }
    }

    private String key(String email) {
        return email == null ? "" : email.toLowerCase();
    }
}
