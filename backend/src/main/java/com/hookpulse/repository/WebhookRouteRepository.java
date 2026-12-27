package com.hookpulse.repository;

import com.hookpulse.entity.WebhookRoute;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface WebhookRouteRepository extends JpaRepository<WebhookRoute, UUID> {

    Optional<WebhookRoute> findByRouteKey(String routeKey);

    Optional<WebhookRoute> findByRouteKeyAndActiveTrue(String routeKey);

    boolean existsByRouteKey(String routeKey);
}
