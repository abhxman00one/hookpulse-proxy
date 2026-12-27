package com.hookpulse.repository;

import com.hookpulse.entity.DeliveryAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeliveryAttemptRepository extends JpaRepository<DeliveryAttempt, UUID> {

    List<DeliveryAttempt> findByEventIdOrderByAttemptedAtDesc(UUID eventId);

    Optional<DeliveryAttempt> findFirstByEventIdOrderByAttemptedAtDesc(UUID eventId);
}
