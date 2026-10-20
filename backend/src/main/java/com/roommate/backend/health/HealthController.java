package com.roommate.backend.health;

import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class HealthController {

    private final JdbcTemplate jdbcTemplate;

    public HealthController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        Integer users = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM app_user", Integer.class);
        return Map.of(
            "data", Map.of("status", "ok", "users", users),
            "requestId", UUID.randomUUID().toString()
        );
    }
}