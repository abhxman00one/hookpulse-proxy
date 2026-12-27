package com.hookpulse.service;

import com.hookpulse.dto.DeliveryAttemptResponse;
import com.hookpulse.entity.DeliveryAttempt;
import com.hookpulse.entity.EventStatus;
import com.hookpulse.entity.WebhookEvent;
import com.hookpulse.exception.ResourceNotFoundException;
import com.hookpulse.repository.DeliveryAttemptRepository;
import com.hookpulse.repository.WebhookEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.Reader;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeliveryService {

    private static final int MAX_RESPONSE_BODY_CHARS = 16_384;

    private static final Set<String> HOP_BY_HOP_HEADERS = Set.of(
            "host",
            "content-length",
            "transfer-encoding",
            "connection",
            "keep-alive",
            "proxy-authenticate",
            "proxy-authorization",
            "te",
            "trailer",
            "upgrade"
    );

    // 30s -> 2m -> 10m -> 30m -> 1h
    static final List<Duration> BACKOFF_SCHEDULE = List.of(
            Duration.ofSeconds(30),
            Duration.ofMinutes(2),
            Duration.ofMinutes(10),
            Duration.ofMinutes(30),
            Duration.ofHours(1)
    );

    private final OkHttpClient okHttpClient;
    private final WebhookEventRepository eventRepository;
    private final DeliveryAttemptRepository attemptRepository;
    private final TransactionTemplate transactionTemplate;
    private final TargetUrlValidator targetUrlValidator;
    private final DeadLetterAlertService deadLetterAlertService;

    @Async("deliveryExecutor")
    public void deliverAsync(UUID eventId) {
        try {
            deliverInternal(eventId, false);
        } catch (Exception ex) {
            log.error("Unexpected failure while delivering event {}: {}", eventId, ex.getMessage(), ex);
        }
    }

    public DeliveryAttemptResponse deliverNow(UUID eventId) {
        return deliverInternal(eventId, true);
    }

    public Duration computeBackoffDelay(int failedAttemptCount) {
        int index = Math.max(0, Math.min(failedAttemptCount - 1, BACKOFF_SCHEDULE.size() - 1));
        return BACKOFF_SCHEDULE.get(index);
    }

    private DeliveryAttemptResponse deliverInternal(UUID eventId, boolean manualReplay) {
        DeliveryTarget target = transactionTemplate.execute(status -> {
            WebhookEvent event = eventRepository.findById(eventId)
                    .orElseThrow(() -> new ResourceNotFoundException("Event not found: " + eventId));
            return new DeliveryTarget(
                    event.getId(),
                    event.getRoute().getTargetUrl(),
                    event.getRoute().getMaxRetries(),
                    new LinkedHashMap<>(event.getHeaders()),
                    event.getRawPayload(),
                    event.getAttemptCount() + 1
            );
        });

        if (target == null) {
            throw new ResourceNotFoundException("Event not found: " + eventId);
        }

        long startNanos = System.nanoTime();
        Integer httpStatus = null;
        String responseBody = null;
        String errorMessage = null;
        boolean success = false;

        try {
            targetUrlValidator.validate(target.targetUrl());
            Request request = buildRequest(target);
            try (Response response = okHttpClient.newCall(request).execute()) {
                httpStatus = response.code();
                success = response.isSuccessful();
                ResponseBody body = response.body();
                if (body != null) {
                    responseBody = readTruncated(body);
                }
                if (!success) {
                    errorMessage = "Target returned HTTP " + httpStatus;
                }
            }
        } catch (IllegalArgumentException ex) {
            errorMessage = ex.getMessage();
        } catch (IOException ex) {
            errorMessage = ex.getClass().getSimpleName() + ": " + ex.getMessage();
        }

        long latencyMs = Math.max(0L, (System.nanoTime() - startNanos) / 1_000_000L);

        final Integer finalStatus = httpStatus;
        final String finalBody = responseBody;
        final String finalError = errorMessage;
        final boolean finalSuccess = success;

        return transactionTemplate.execute(txStatus -> {
            WebhookEvent event = eventRepository.findById(eventId)
                    .orElseThrow(() -> new ResourceNotFoundException("Event not found: " + eventId));

            int nextAttemptCount = event.getAttemptCount() + 1;
            event.setAttemptCount(nextAttemptCount);

            boolean becameDeadLetter = false;
            if (finalSuccess) {
                event.setStatus(EventStatus.DELIVERED);
                event.setNextRetryAt(null);
            } else if (nextAttemptCount >= event.getRoute().getMaxRetries()) {
                becameDeadLetter = event.getStatus() != EventStatus.DEAD_LETTER;
                event.setStatus(EventStatus.DEAD_LETTER);
                event.setNextRetryAt(null);
            } else {
                event.setStatus(EventStatus.RETRYING);
                Duration delay = computeBackoffDelay(nextAttemptCount);
                event.setNextRetryAt(Instant.now().plus(delay));
            }

            eventRepository.save(event);

            DeliveryAttempt attempt = DeliveryAttempt.builder()
                    .event(event)
                    .httpStatus(finalStatus)
                    .responseBody(finalBody)
                    .latencyMs(latencyMs)
                    .errorMessage(finalError)
                    .build();

            DeliveryAttempt savedAttempt = attemptRepository.save(attempt);

            if (becameDeadLetter) {
                UUID deadEventId = event.getId();
                String routeKey = event.getRoute().getRouteKey();
                Runnable alert = () -> deadLetterAlertService.notifyDeadLetter(
                        deadEventId, routeKey, nextAttemptCount, finalStatus, finalError
                );
                if (TransactionSynchronizationManager.isSynchronizationActive()) {
                    TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            alert.run();
                        }
                    });
                } else {
                    alert.run();
                }
            }

            log.info("Delivered event {} (replay={}, attempt={}/{}): status={}, http={}, latency={}ms",
                    event.getId(), manualReplay, nextAttemptCount, event.getRoute().getMaxRetries(),
                    event.getStatus(), finalStatus, latencyMs);

            return new DeliveryAttemptResponse(
                    savedAttempt.getId(),
                    savedAttempt.getHttpStatus(),
                    savedAttempt.getResponseBody(),
                    savedAttempt.getLatencyMs(),
                    savedAttempt.getErrorMessage(),
                    savedAttempt.getAttemptedAt()
            );
        });
    }

    private Request buildRequest(DeliveryTarget target) {
        String contentTypeHeader = findHeaderIgnoreCase(target.headers(), "content-type");
        MediaType mediaType = parseMediaType(contentTypeHeader);

        RequestBody requestBody = RequestBody.create(
                target.rawPayload() == null ? "" : target.rawPayload(),
                mediaType
        );

        Request.Builder builder = new Request.Builder()
                .url(target.targetUrl())
                .post(requestBody);

        target.headers().forEach((name, value) -> {
            if (name != null && value != null && !HOP_BY_HOP_HEADERS.contains(name.toLowerCase(Locale.ROOT))) {
                try {
                    builder.header(name, value);
                } catch (IllegalArgumentException ex) {
                    log.debug("Skipping header '{}' due to invalid characters: {}", name, ex.getMessage());
                }
            }
        });

        builder.header("X-HookPulse-Event-Id", target.eventId().toString());
        builder.header("X-HookPulse-Attempt", String.valueOf(target.nextAttemptNumber()));

        return builder.build();
    }

    private MediaType parseMediaType(String headerValue) {
        if (headerValue != null && !headerValue.isBlank()) {
            MediaType parsed = MediaType.parse(headerValue);
            if (parsed != null) {
                return parsed;
            }
        }
        return MediaType.get("application/json; charset=utf-8");
    }

    private String findHeaderIgnoreCase(Map<String, String> headers, String targetName) {
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(targetName)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private String readTruncated(ResponseBody body) throws IOException {
        try (Reader reader = body.charStream()) {
            char[] buffer = new char[4096];
            StringBuilder sb = new StringBuilder();
            int read;
            while ((read = reader.read(buffer)) != -1) {
                int remaining = MAX_RESPONSE_BODY_CHARS - sb.length();
                if (read <= remaining) {
                    sb.append(buffer, 0, read);
                } else {
                    sb.append(buffer, 0, remaining);
                    sb.append("\n...[truncated]");
                    break;
                }
            }
            return sb.toString();
        }
    }

    private record DeliveryTarget(
            UUID eventId,
            String targetUrl,
            int maxRetries,
            Map<String, String> headers,
            String rawPayload,
            int nextAttemptNumber
    ) {
    }
}
