package com.auctobid.controller;

import com.auctobid.dto.HealthResponse;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/health")
public class HealthController {

    @Value("${auctobid.environment:development}")
    private String environment;

    @Value("${auctobid.git-commit-sha:}")
    private String commitSha;

    @GetMapping
    public ResponseEntity<HealthResponse> health() {
        Instant now = Instant.now();
        String shortCommit = (commitSha != null && commitSha.length() >= 7)
                ? commitSha.substring(0, 7)
                : (commitSha != null && !commitSha.isBlank() ? commitSha : "local");

        return ResponseEntity.ok(new HealthResponse(
                true,
                "auctobid-api",
                "ok",
                environment,
                "1.0.0",
                shortCommit,
                "AuctoBid API is running",
                now,
                now
        ));
    }
}
