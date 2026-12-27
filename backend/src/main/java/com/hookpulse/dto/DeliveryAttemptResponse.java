package com.hookpulse.dto;

import java.time.Instant;
import java.util.UUID;

public record DeliveryAttemptResponse(
        UUID id,
        Integer httpStatus,
        String responseBody,
        long latencyMs,
        String errorMessage,
        Instant attemptedAt
) {
}
