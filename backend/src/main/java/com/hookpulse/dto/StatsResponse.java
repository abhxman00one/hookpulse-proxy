package com.hookpulse.dto;

public record StatsResponse(
        long totalEvents,
        long deliveredCount,
        long retryingCount,
        long pendingCount,
        long deadLetterCount,
        double deliveredRate
) {
}
