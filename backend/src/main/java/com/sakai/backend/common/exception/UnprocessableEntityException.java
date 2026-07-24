package com.sakai.backend.common.exception;

/** Maps to HTTP 422. */
public class UnprocessableEntityException extends RuntimeException {
    public UnprocessableEntityException(String message) {
        super(message);
    }
}
