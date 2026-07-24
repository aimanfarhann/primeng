package com.sakai.backend.auth.dto;

/**
 * Successful login payload: the signed JWT plus the authenticated user.
 */
public record AuthResponse(String token, String tokenType, long expiresInMs, UserDto user) {
}
