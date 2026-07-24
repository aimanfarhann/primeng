package com.sakai.backend.user;

/**
 * Account status. Only {@link #ACTIVE} accounts may authenticate.
 */
public enum UserStatus {
    ACTIVE,
    DISABLED
}
