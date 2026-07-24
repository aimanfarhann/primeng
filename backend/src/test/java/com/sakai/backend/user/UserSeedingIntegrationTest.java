package com.sakai.backend.user;

import static org.assertj.core.api.Assertions.assertThat;

import com.sakai.backend.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Proves the Flyway-migrated schema, entity mapping, and seeding all work
 * against a real PostgreSQL instance.
 */
class UserSeedingIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Test
    void seedsAdminAndCustomerAccounts() {
        assertThat(userRepository.findByEmail("admin@sakai.dev"))
                .isPresent()
                .get()
                .satisfies(user -> assertThat(user.getRole()).isEqualTo(Role.ADMIN));

        assertThat(userRepository.findByEmail("user@sakai.dev"))
                .isPresent()
                .get()
                .satisfies(user -> {
                    assertThat(user.getRole()).isEqualTo(Role.CUSTOMER);
                    assertThat(user.getId()).isNotNull();
                    assertThat(user.isEnabled()).isTrue();
                });
    }
}
