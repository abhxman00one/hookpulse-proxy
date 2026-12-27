package com.hookpulse.service;

import com.hookpulse.dto.IngestResponse;
import com.hookpulse.entity.EventStatus;
import com.hookpulse.entity.WebhookEvent;
import com.hookpulse.entity.WebhookRoute;
import com.hookpulse.exception.ResourceNotFoundException;
import com.hookpulse.repository.WebhookEventRepository;
import com.hookpulse.repository.WebhookRouteRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class IngestService {

    private final WebhookRouteRepository routeRepository;
    private final WebhookEventRepository eventRepository;
    private final DeliveryService deliveryService;
    private final SignatureService signatureService;

    @Transactional
    public IngestResponse ingest(String routeKey, String rawPayload, HttpServletRequest request) {
        WebhookRoute route = routeRepository.findByRouteKeyAndActiveTrue(routeKey)
                .orElseThrow(() -> new ResourceNotFoundException("Active route not found for key: " + routeKey));

        Map<String, String> headers = extractHeaders(request);
        String payload = rawPayload == null ? "" : rawPayload;

        SignatureService.VerificationResult verification =
                signatureService.verify(route.getSigningSecret(), payload, headers);

        boolean signatureFailed = verification.required() && !verification.valid();
        EventStatus initialStatus = signatureFailed ? EventStatus.DEAD_LETTER : EventStatus.PENDING;

        WebhookEvent event = WebhookEvent.builder()
                .route(route)
                .headers(headers)
                .rawPayload(payload)
                .status(initialStatus)
                .attemptCount(0)
                .signatureValid(verification.required() ? verification.valid() : null)
                .signatureProvider(verification.provider())
                .build();

        WebhookEvent saved = eventRepository.save(event);
        UUID eventId = saved.getId();

        if (signatureFailed) {
            return new IngestResponse(eventId, route.getRouteKey(), initialStatus.name(), false, verification.reason());
        }

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deliveryService.deliverAsync(eventId);
                }
            });
        } else {
            deliveryService.deliverAsync(eventId);
        }

        Boolean sigValid = verification.required() ? Boolean.TRUE : null;
        return new IngestResponse(eventId, route.getRouteKey(), EventStatus.PENDING.name(), sigValid, null);
    }

    private Map<String, String> extractHeaders(HttpServletRequest request) {
        Map<String, String> headers = new LinkedHashMap<>();
        Enumeration<String> headerNames = request.getHeaderNames();
        if (headerNames == null) {
            return headers;
        }
        while (headerNames.hasMoreElements()) {
            String name = headerNames.nextElement();
            String value = String.join(", ", Collections.list(request.getHeaders(name)));
            headers.put(name, value);
        }
        return headers;
    }
}
