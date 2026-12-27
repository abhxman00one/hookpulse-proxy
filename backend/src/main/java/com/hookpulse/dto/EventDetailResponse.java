package com.hookpulse.dto;

import com.hookpulse.entity.EventStatus;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record EventDetailResponse(
        UUID id,
        UUID routeId,
        String routeName,
        String routeKey,
        String targetUrl,
        EventStatus status,
        int attemptCount,
        int maxRetries,
        Instant nextRetryAt,
        Boolean signatureValid,
        String signatureProvider,
        Map<String, String> headers,
        String rawPayload,
        Instant createdAt,
        Instant updatedAt,
        List<DeliveryAttemptResponse> attempts
) {
}
