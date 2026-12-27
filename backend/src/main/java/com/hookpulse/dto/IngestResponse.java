package com.hookpulse.dto;

import java.util.UUID;

public record IngestResponse(
        UUID eventId,
        String routeKey,
        String status
) {
}
