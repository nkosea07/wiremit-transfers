package com.wiremit.transfers.health;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;

/**
 * Our own health endpoint rather than Actuator: the brief asks for exactly {"status": "ok"},
 * while Actuator answers {"status": "UP"}.
 */
@RestController
@Tag(name = "Health")
public class HealthController {

    private static final Logger log = LoggerFactory.getLogger(HealthController.class);

    private final JdbcClient jdbc;

    public HealthController(DataSource dataSource) {
        // A dedicated client so the short timeout applies to the health check only.
        JdbcTemplate template = new JdbcTemplate(dataSource);
        template.setQueryTimeout(2); // seconds
        this.jdbc = JdbcClient.create(template);
    }

    @GetMapping("/health")
    @Operation(summary = "Service and database health")
    @ApiResponse(responseCode = "200", description = "Up: {\"status\":\"ok\"}")
    @ApiResponse(responseCode = "503", description = "Database unreachable: {\"status\":\"error\",\"detail\":\"database unreachable\"}")
    public ResponseEntity<HealthResponse> health() {
        try {
            jdbc.sql("SELECT 1").query(Integer.class).single();
            return ResponseEntity.ok(HealthResponse.ok());
        } catch (DataAccessException e) {
            log.warn("Health check failed: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(HealthResponse.error("database unreachable"));
        }
    }
}
