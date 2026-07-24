package com.sakai.backend.common.exception;

/**
 * The caller is authenticated but not allowed to perform this action (HTTP 403) —
 * e.g. reviewing a product they have not purchased.
 */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
