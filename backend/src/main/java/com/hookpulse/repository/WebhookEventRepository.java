package com.hookpulse.repository;

import com.hookpulse.entity.EventStatus;
import com.hookpulse.entity.WebhookEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface WebhookEventRepository extends JpaRepository<WebhookEvent, UUID> {

    List<WebhookEvent> findTop50ByStatusAndNextRetryAtLessThanEqualOrderByNextRetryAtAsc(
            EventStatus status,
            Instant now
    );

    Page<WebhookEvent> findByRouteIdAndStatusOrderByCreatedAtDesc(
            UUID routeId,
            EventStatus status,
            Pageable pageable
    );

    Page<WebhookEvent> findByRouteIdOrderByCreatedAtDesc(UUID routeId, Pageable pageable);

    Page<WebhookEvent> findByStatusOrderByCreatedAtDesc(EventStatus status, Pageable pageable);

    Page<WebhookEvent> findAllByOrderByCreatedAtDesc(Pageable pageable);

    long countByStatus(EventStatus status);
}
