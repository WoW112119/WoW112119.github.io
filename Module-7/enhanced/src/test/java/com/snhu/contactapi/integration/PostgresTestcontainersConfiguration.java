package com.snhu.contactapi.integration;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Starts a throwaway PostgreSQL container for tests that need the real
 * database.
 *
 * {@code @ServiceConnection} points the application's DataSource (and Flyway)
 * at the container, replacing the DB_URL / DB_USERNAME / DB_PASSWORD
 * variables, so tests need no credentials and no manually started server.
 * The image matches docker-compose.yml.
 *
 * The container is a bean, so it lives as long as the Spring test context.
 * Every test class that imports this configuration (with the same other
 * settings) reuses the same cached context, and therefore the same container.
 *
 * Test classes using it are annotated {@code @Testcontainers(disabledWithoutDocker = true)}:
 * on a machine without Docker they are skipped rather than failed; in CI
 * (GitHub's ubuntu-latest runners have Docker) they always run.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestcontainersConfiguration {

    static final DockerImageName POSTGRES_IMAGE = DockerImageName.parse("postgres:17-alpine");

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer(POSTGRES_IMAGE);
    }
}
