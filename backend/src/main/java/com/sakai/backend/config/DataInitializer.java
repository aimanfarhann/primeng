package com.sakai.backend.config;

import com.sakai.backend.user.Role;
import com.sakai.backend.user.User;
import com.sakai.backend.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Seeds a couple of demo accounts on startup so the app is usable out of the
 * box. Idempotent: existing users are left untouched.
 */
@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        seedUser("Admin User", "admin@sakai.dev", "admin123", Role.ADMIN);
        seedUser("Standard User", "user@sakai.dev", "user123", Role.CUSTOMER);
        seedUser("Second Customer", "user2@sakai.dev", "user123", Role.CUSTOMER);
    }

    private void seedUser(String name, String email, String rawPassword, Role role) {
        if (userRepository.existsByEmail(email)) {
            return;
        }
        userRepository.save(new User(name, email, passwordEncoder.encode(rawPassword), role));
        log.info("Seeded {} account: {}", role, email);
    }
}
