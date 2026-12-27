package com.hookpulse.dto;

import java.time.Instant;
import java.util.UUID;

public record RouteResponse(
        UUID id,
        String name,
        String routeKey,
        String targetUrl,
        boolean hasSigningSecret,
        int maxRetries,
        boolean active,
        Instant createdAt
) {
}
