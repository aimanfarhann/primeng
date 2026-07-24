package com.sakai.backend.common.exception;

/** Maps to HTTP 429. */
public class RateLimitException extends RuntimeException {
    public RateLimitException(String message) {
        super(message);
    }
}
