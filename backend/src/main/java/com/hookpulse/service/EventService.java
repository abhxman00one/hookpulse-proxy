package com.hookpulse.service;

import com.hookpulse.dto.DeliveryAttemptResponse;
import com.hookpulse.dto.EventDetailResponse;
import com.hookpulse.dto.EventSummaryResponse;
import com.hookpulse.dto.StatsResponse;
import com.hookpulse.entity.DeliveryAttempt;
import com.hookpulse.entity.EventStatus;
import com.hookpulse.entity.WebhookEvent;
import com.hookpulse.exception.ResourceNotFoundException;
import com.hookpulse.repository.DeliveryAttemptRepository;
import com.hookpulse.repository.WebhookEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EventService {

    private final WebhookEventRepository eventRepository;
    private final DeliveryAttemptRepository attemptRepository;

    @Transactional(readOnly = true)
    public Page<EventSummaryResponse> listEvents(UUID routeId, EventStatus status, Pageable pageable) {
        Page<WebhookEvent> page;
        if (routeId != null && status != null) {
            page = eventRepository.findByRouteIdAndStatusOrderByCreatedAtDesc(routeId, status, pageable);
        } else if (routeId != null) {
            page = eventRepository.findByRouteIdOrderByCreatedAtDesc(routeId, pageable);
        } else if (status != null) {
            page = eventRepository.findByStatusOrderByCreatedAtDesc(status, pageable);
        } else {
            page = eventRepository.findAllByOrderByCreatedAtDesc(pageable);
        }

        return page.map(this::toSummary);
    }

    @Transactional(readOnly = true)
    public EventDetailResponse getEvent(UUID id) {
        WebhookEvent event = eventRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found: " + id));

        List<DeliveryAttemptResponse> attempts = attemptRepository.findByEventIdOrderByAttemptedAtDesc(id)
                .stream()
                .map(this::toAttemptResponse)
                .toList();

        return new EventDetailResponse(
                event.getId(),
                event.getRoute().getId(),
                event.getRoute().getName(),
                event.getRoute().getRouteKey(),
                event.getRoute().getTargetUrl(),
                event.getStatus(),
                event.getAttemptCount(),
                event.getRoute().getMaxRetries(),
                event.getNextRetryAt(),
                event.getSignatureValid(),
                event.getSignatureProvider(),
                event.getHeaders(),
                event.getRawPayload(),
                event.getCreatedAt(),
                event.getUpdatedAt(),
                attempts
        );
    }

    @Transactional(readOnly = true)
    public StatsResponse getStats() {
        long total = eventRepository.count();
        long delivered = eventRepository.countByStatus(EventStatus.DELIVERED);
        long retrying = eventRepository.countByStatus(EventStatus.RETRYING);
        long pending = eventRepository.countByStatus(EventStatus.PENDING);
        long deadLetter = eventRepository.countByStatus(EventStatus.DEAD_LETTER);
        double rate = total == 0 ? 0.0 : Math.round((delivered * 1000.0) / total) / 10.0;

        return new StatsResponse(total, delivered, retrying, pending, deadLetter, rate);
    }

    private EventSummaryResponse toSummary(WebhookEvent event) {
        Optional<DeliveryAttempt> latest = attemptRepository.findFirstByEventIdOrderByAttemptedAtDesc(event.getId());
        return new EventSummaryResponse(
                event.getId(),
                event.getRoute().getId(),
                event.getRoute().getName(),
                event.getRoute().getRouteKey(),
                event.getStatus(),
                event.getAttemptCount(),
                event.getRoute().getMaxRetries(),
                latest.map(DeliveryAttempt::getHttpStatus).orElse(null),
                latest.map(DeliveryAttempt::getLatencyMs).orElse(null),
                event.getNextRetryAt(),
                event.getSignatureValid(),
                event.getSignatureProvider(),
                event.getCreatedAt(),
                event.getUpdatedAt()
        );
    }

    private DeliveryAttemptResponse toAttemptResponse(DeliveryAttempt attempt) {
        return new DeliveryAttemptResponse(
                attempt.getId(),
                attempt.getHttpStatus(),
                attempt.getResponseBody(),
                attempt.getLatencyMs(),
                attempt.getErrorMessage(),
                attempt.getAttemptedAt()
        );
    }
}
