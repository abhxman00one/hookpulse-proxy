package com.hookpulse.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
public class DeadLetterAlertService {

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private final OkHttpClient okHttpClient;
    private final ObjectMapper objectMapper;
    private final TargetUrlValidator targetUrlValidator;
    private final String webhookUrl;

    public DeadLetterAlertService(
            OkHttpClient okHttpClient,
            ObjectMapper objectMapper,
            TargetUrlValidator targetUrlValidator,
            @Value("${hookpulse.alerts.dead-letter-webhook-url:}") String webhookUrl
    ) {
        this.okHttpClient = okHttpClient;
        this.objectMapper = objectMapper;
        this.targetUrlValidator = targetUrlValidator;
        this.webhookUrl = webhookUrl == null ? "" : webhookUrl.trim();
    }

    @Async("deliveryExecutor")
    public void notifyDeadLetter(UUID eventId, String routeKey, int attemptCount, Integer httpStatus, String error) {
        if (webhookUrl.isEmpty()) {
            return;
        }

        try {
            targetUrlValidator.validate(webhookUrl);

            String summary = "HookPulse DEAD_LETTER: route=" + routeKey
                    + ", eventId=" + eventId
                    + ", attempts=" + attemptCount
                    + (httpStatus != null ? ", http=" + httpStatus : "")
                    + (error != null ? ", error=" + error : "");

            // Compatible with Slack ("text"), Discord ("content"), and generic webhook receivers
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("text", summary);
            body.put("content", summary);
            body.put("eventId", eventId.toString());
            body.put("routeKey", routeKey);
            body.put("attemptCount", attemptCount);
            body.put("httpStatus", httpStatus);
            body.put("error", error);

            String json = objectMapper.writeValueAsString(body);
            Request request = new Request.Builder()
                    .url(webhookUrl)
                    .post(RequestBody.create(json, JSON))
                    .build();

            try (Response response = okHttpClient.newCall(request).execute()) {
                if (!response.isSuccessful()) {
                    log.warn("Dead-letter alert webhook returned HTTP {}", response.code());
                }
            }
        } catch (Exception ex) {
            log.warn("Failed to send dead-letter alert for event {}: {}", eventId, ex.getMessage());
        }
    }
}
