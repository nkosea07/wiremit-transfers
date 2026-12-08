package com.wiremit.transfers;

import com.wiremit.transfers.auth.RateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * Base for full-stack tests against a real PostgreSQL 16, loaded with the same db/schema.sql that Compose uses.
 * test-data.sql truncates and re-seeds before every test, so tests are independent.
 * <p>
 * One container for every subclass (started once here, removed by Testcontainers when the JVM exits),
 * so all integration test classes share one database and one Spring context.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Sql("/test-data.sql")
public abstract class PostgresIntegrationTest {

    @ServiceConnection
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withCommand("postgres", "-c", "timezone=UTC")
            .withCopyFileToContainer(MountableFile.forHostPath("db/schema.sql"),
                    "/docker-entrypoint-initdb.d/01-schema.sql");

    static {
        postgres.start();
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JdbcClient jdbc;

    @Autowired
    @Qualifier("signInRateLimiter")
    RateLimiter signInLimiter;

    @Autowired
    @Qualifier("registrationRateLimiter")
    RateLimiter registrationLimiter;

    @BeforeEach
    void resetRateLimits() {
        signInLimiter.reset();
        registrationLimiter.reset();
    }
}
