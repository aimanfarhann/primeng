package com.sakai.backend.auth.dto;

import com.sakai.backend.user.User;
import java.util.UUID;

/**
 * Public representation of a user. Never exposes the password hash.
 */
public record UserDto(UUID id, String name, String email, String role) {

    public static UserDto from(User user) {
        return new UserDto(user.getId(), user.getName(), user.getEmail(), user.getRole().name());
    }
}
