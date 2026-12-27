package com.hookpulse.controller;

import com.hookpulse.dto.DeliveryAttemptResponse;
import com.hookpulse.dto.EventDetailResponse;
import com.hookpulse.dto.EventSummaryResponse;
import com.hookpulse.dto.StatsResponse;
import com.hookpulse.entity.EventStatus;
import com.hookpulse.service.DeliveryService;
import com.hookpulse.service.EventService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/events")
@RequiredArgsConstructor
@Tag(name = "Events", description = "Inspect webhook events, stats, and replay deliveries")
public class EventController {

    private static final int MAX_PAGE_SIZE = 100;

    private final EventService eventService;
    private final DeliveryService deliveryService;

    @GetMapping
    @Operation(summary = "List webhook events", description = "Returns paginated events ordered newest first, optionally filtered by routeId and status.")
    public Page<EventSummaryResponse> listEvents(
            @RequestParam(required = false) UUID routeId,
            @RequestParam(required = false) EventStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        Pageable pageable = PageRequest.of(safePage, safeSize);
        return eventService.listEvents(routeId, status, pageable);
    }

    @GetMapping("/stats")
    @Operation(summary = "Get event delivery statistics")
    public StatsResponse getStats() {
        return eventService.getStats();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get event details", description = "Returns full raw payload, captured headers, and delivery attempt history.")
    public EventDetailResponse getEvent(@PathVariable UUID id) {
        return eventService.getEvent(id);
    }

    @PostMapping("/{id}/replay")
    @Operation(summary = "Replay an event", description = "Immediately re-attempts delivery and records a new delivery attempt.")
    public ResponseEntity<DeliveryAttemptResponse> replayEvent(@PathVariable UUID id) {
        DeliveryAttemptResponse attempt = deliveryService.deliverNow(id);
        return ResponseEntity.ok(attempt);
    }
}
