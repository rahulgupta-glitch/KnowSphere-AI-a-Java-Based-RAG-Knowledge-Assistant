package com.knowsphere.api;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Liveness + database readiness. Deliberately reveals nothing else (no versions, hosts or configuration). */
@RestController
@RequestMapping("/api/v1/health")
public class HealthController {
    private static final Logger log = LoggerFactory.getLogger(HealthController.class);
    private final JdbcClient jdbc;

    public HealthController(JdbcClient jdbc) { this.jdbc = jdbc; }

    @GetMapping
    public ResponseEntity<Map<String, String>> health() {
        try {
            jdbc.sql("SELECT 1").query(Integer.class).single();
            return ResponseEntity.ok(Map.of("status", "UP"));
        } catch (RuntimeException e) {
            log.warn("Health check: database unavailable");
            return ResponseEntity.status(503).body(Map.of("status", "DOWN"));
        }
    }
}
