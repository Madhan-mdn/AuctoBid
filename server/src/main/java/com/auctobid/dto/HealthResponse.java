package com.auctobid.dto;

import java.time.Instant;

public record HealthResponse(
        boolean success,
        String service,
        String status,
        String environment,
        String version,
        String commit,
        String message,
        Instant timestamp,
        Instant serverTime
) {
}
