package com.sakai.backend.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Base class for integration tests against a real PostgreSQL 16 (Flyway migrates
 * it, Hibernate validates).
 *
 * <p>Preferred path: a throwaway Testcontainers Postgres. If Docker is not
 * reachable by the bundled docker-java client (e.g. a Docker Engine version it
 * cannot handshake with), it transparently falls back to the compose-managed
 * {@code sakai_test} database on localhost:5432. Either way the tests exercise
 * real PostgreSQL, never H2. See docs/DECISIONS.md.
 */
@SpringBootTest
public abstract class AbstractIntegrationTest {

    private static final PostgreSQLContainer<?> POSTGRES = startContainerOrNull();

    private static PostgreSQLContainer<?> startContainerOrNull() {
        try {
            PostgreSQLContainer<?> container = new PostgreSQLContainer<>("postgres:16")
                    .withDatabaseName("sakai_test");
            container.start();
            return container;
        } catch (Throwable dockerUnavailable) {
            return null;
        }
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        if (POSTGRES != null) {
            registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
            registry.add("spring.datasource.username", POSTGRES::getUsername);
            registry.add("spring.datasource.password", POSTGRES::getPassword);
        } else {
            registry.add("spring.datasource.url",
                    () -> System.getProperty("it.datasource.url", "jdbc:postgresql://localhost:5432/sakai_test"));
            registry.add("spring.datasource.username", () -> System.getProperty("it.datasource.username", "sakai"));
            registry.add("spring.datasource.password", () -> System.getProperty("it.datasource.password", "sakai"));
        }
        // Effectively disable the scheduled outbox drain in tests so it never races
        // tests that drive the drain manually; tests fire drain()/processOne() directly.
        registry.add("app.notifications.drain-initial-delay-ms", () -> "3600000");
        registry.add("app.notifications.drain-interval-ms", () -> "3600000");
        // Disable the scheduled abandoned-cart reminder; tests invoke run() directly.
        // idle-hours=0 makes any just-created cart eligible.
        registry.add("app.recovery.cart-reminder-initial-delay-ms", () -> "3600000");
        registry.add("app.recovery.cart-reminder-interval-ms", () -> "3600000");
        registry.add("app.recovery.cart-idle-hours", () -> "0");
    }
}
