package com.snhu.contactapi;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.snhu.contactapi.controller.ContactController;
import com.snhu.contactapi.integration.PostgresTestcontainersConfiguration;

/**
 * Smoke test: the full Spring application starts against a real PostgreSQL
 * database (Flyway migrates the schema, Hibernate validates the entities
 * against it, and the task heap loads) and wires the controller.
 * Skipped on machines without Docker; always runs in CI.
 */
@SpringBootTest
@Import(PostgresTestcontainersConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
public class ContactApiApplicationTest {

    @Autowired
    private ContactController contactController;

    @Test
    public void contextLoads() {
        assertNotNull(contactController);
    }
}
