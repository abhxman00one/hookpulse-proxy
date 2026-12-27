package com.hookpulse.service;

import com.hookpulse.dto.CreateRouteRequest;
import com.hookpulse.dto.RouteResponse;
import com.hookpulse.entity.WebhookRoute;
import com.hookpulse.exception.ConflictException;
import com.hookpulse.exception.ResourceNotFoundException;
import com.hookpulse.repository.WebhookRouteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RouteService {

    private static final String SLUG_ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final WebhookRouteRepository routeRepository;
    private final TargetUrlValidator targetUrlValidator;

    @Value("${hookpulse.retry.default-max-retries:5}")
    private int defaultMaxRetries;

    @Transactional(readOnly = true)
    public List<RouteResponse> listRoutes() {
        return routeRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"))
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public RouteResponse createRoute(CreateRouteRequest request) {
        String targetUrl = request.targetUrl().trim();
        targetUrlValidator.validate(targetUrl);

        String routeKey = (request.routeKey() == null || request.routeKey().isBlank())
                ? generateUniqueRouteKey(request.name())
                : request.routeKey().trim().toLowerCase(Locale.ROOT);

        if (routeRepository.existsByRouteKey(routeKey)) {
            throw new ConflictException("Route key '" + routeKey + "' is already in use");
        }

        int maxRetries = request.maxRetries() != null ? request.maxRetries() : defaultMaxRetries;
        String secret = (request.signingSecret() == null || request.signingSecret().isBlank())
                ? null
                : request.signingSecret().trim();

        WebhookRoute route = WebhookRoute.builder()
                .name(request.name().trim())
                .routeKey(routeKey)
                .targetUrl(targetUrl)
                .signingSecret(secret)
                .maxRetries(maxRetries)
                .active(true)
                .build();

        return toResponse(routeRepository.save(route));
    }

    @Transactional
    public void deleteRoute(UUID id) {
        if (!routeRepository.existsById(id)) {
            throw new ResourceNotFoundException("Route not found: " + id);
        }
        routeRepository.deleteById(id);
    }

    String generateRouteKey(String name) {
        String base = name.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (base.isEmpty()) {
            base = "route";
        }
        if (base.length() > 40) {
            base = base.substring(0, 40).replaceAll("-+$", "");
        }
        return base + "-" + randomSuffix(6);
    }

    private String generateUniqueRouteKey(String name) {
        for (int i = 0; i < 10; i++) {
            String candidate = generateRouteKey(name);
            if (!routeRepository.existsByRouteKey(candidate)) {
                return candidate;
            }
        }
        return "route-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private String randomSuffix(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(SLUG_ALPHABET.charAt(RANDOM.nextInt(SLUG_ALPHABET.length())));
        }
        return sb.toString();
    }

    private RouteResponse toResponse(WebhookRoute route) {
        return new RouteResponse(
                route.getId(),
                route.getName(),
                route.getRouteKey(),
                route.getTargetUrl(),
                route.getSigningSecret() != null && !route.getSigningSecret().isBlank(),
                route.getMaxRetries(),
                route.isActive(),
                route.getCreatedAt()
        );
    }
}
