package com.sakai.backend.auth;

import com.sakai.backend.auth.dto.RegisterRequest;
import com.sakai.backend.common.exception.ConflictException;
import com.sakai.backend.user.Role;
import com.sakai.backend.user.User;
import com.sakai.backend.user.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Account lifecycle operations that are not purely web concerns.
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /** Registers a new CUSTOMER. Fails with 409 if the email is already taken. */
    @Transactional
    public User register(RegisterRequest request) {
        String email = request.email().toLowerCase();
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("An account with this email already exists");
        }
        User user = new User(
                request.name().trim(),
                email,
                passwordEncoder.encode(request.password()),
                Role.CUSTOMER);
        return userRepository.save(user);
    }
}
