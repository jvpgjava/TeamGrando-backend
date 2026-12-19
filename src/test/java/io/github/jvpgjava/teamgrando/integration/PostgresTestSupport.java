package io.github.jvpgjava.teamgrando.integration;

import java.util.Locale;
import org.springframework.test.context.DynamicPropertyRegistry;

final class PostgresTestSupport {

    private PostgresTestSupport() {}

    static void registerTestDatabaseProperties(DynamicPropertyRegistry registry) {
        String url = requireEnv("TEST_DB_URL");
        String appUser = requireEnv("TEST_DB_USER");
        String appPassword = requireEnv("TEST_DB_PASSWORD");
        String migratorUser = requireEnv("TEST_MIGRATION_DB_USER");
        String migratorPassword = requireEnv("TEST_MIGRATION_DB_PASSWORD");

        validateNonProductionPostgresUrl(url);

        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", () -> appUser);
        registry.add("spring.datasource.password", () -> appPassword);
        registry.add("spring.flyway.user", () -> migratorUser);
        registry.add("spring.flyway.password", () -> migratorPassword);
    }

    static String requireEnv(String key) {
        String value = System.getProperty(key);
        if (value == null || value.isBlank()) {
            value = System.getenv(key);
        }
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    "Missing required native PostgreSQL test configuration variable: " + key);
        }
        return value;
    }

    static void validateNonProductionPostgresUrl(String url) {
        String normalized = url.toLowerCase(Locale.ROOT);
        if (!normalized.startsWith("jdbc:postgresql://")) {
            throw new IllegalStateException(
                    "Integration tests require native PostgreSQL JDBC URL, got: " + url);
        }
        if (normalized.contains("prod")) {
            throw new IllegalStateException(
                    "Refusing to run integration tests against a production-like database URL.");
        }
    }
}
