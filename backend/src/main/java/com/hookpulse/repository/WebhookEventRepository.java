package com.hookpulse.repository;

import com.hookpulse.entity.EventStatus;
import com.hookpulse.entity.WebhookEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    @Query(value = """
            SELECT id
            FROM webhook_events
            WHERE status = 'RETRYING'
              AND next_retry_at <= :now
            ORDER BY next_retry_at ASC
            LIMIT :batchSize
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<UUID> findDueRetryIdsForUpdate(
            @Param("now") Instant now,
            @Param("batchSize") int batchSize
    );

    @Modifying
    @Query("""
            UPDATE WebhookEvent e
            SET e.status = :newStatus,
                e.nextRetryAt = NULL,
                e.updatedAt = :now
            WHERE e.id IN :ids
            """)
    int markEventsClaimed(
            @Param("ids") List<UUID> ids,
            @Param("newStatus") EventStatus newStatus,
            @Param("now") Instant now
    );

    long countByStatus(EventStatus status);
}
