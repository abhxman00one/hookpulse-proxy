package com.hookpulse.dto;

import java.util.UUID;

public record IngestResponse(
        UUID eventId,
        String routeKey,
        String status,
        Boolean signatureValid,
        String error
) {
    public IngestResponse(UUID eventId, String routeKey, String status) {
        this(eventId, routeKey, status, null, null);
    }
}
