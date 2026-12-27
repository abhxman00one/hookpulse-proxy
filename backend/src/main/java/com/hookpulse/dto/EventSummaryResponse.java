package com.hookpulse.dto;

import com.hookpulse.entity.EventStatus;

import java.time.Instant;
import java.util.UUID;

public record EventSummaryResponse(
        UUID id,
        UUID routeId,
        String routeName,
        String routeKey,
        EventStatus status,
        int attemptCount,
        int maxRetries,
        Integer lastHttpStatus,
        Long lastLatencyMs,
        Instant nextRetryAt,
        Boolean signatureValid,
        String signatureProvider,
        Instant createdAt,
        Instant updatedAt
) {
}
