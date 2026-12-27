package com.hookpulse.controller;

import com.hookpulse.dto.IngestResponse;
import com.hookpulse.service.IngestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/ingest")
@RequiredArgsConstructor
@Tag(name = "Ingest", description = "Public webhook receiver endpoint")
public class IngestController {

    private final IngestService ingestService;

    @PostMapping("/{routeKey}")
    @Operation(summary = "Receive a webhook", description = "Verifies HMAC signature if the route has a signing secret, saves the raw payload and headers, and dispatches async delivery.")
    public ResponseEntity<IngestResponse> ingest(
            @PathVariable String routeKey,
            @RequestBody(required = false) String rawPayload,
            HttpServletRequest request
    ) {
        IngestResponse response = ingestService.ingest(routeKey, rawPayload, request);
        if (Boolean.FALSE.equals(response.signatureValid())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
        }
        return ResponseEntity.ok(response);
    }
}
