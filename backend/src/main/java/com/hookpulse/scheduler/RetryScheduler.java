package com.hookpulse.scheduler;

import com.hookpulse.entity.EventStatus;
import com.hookpulse.repository.WebhookEventRepository;
import com.hookpulse.service.DeliveryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class RetryScheduler {

    private final WebhookEventRepository eventRepository;
    private final DeliveryService deliveryService;

    @Value("${hookpulse.retry.batch-size:50}")
    private int batchSize = 50;

    @Transactional
    @Scheduled(fixedDelayString = "${hookpulse.retry.poll-interval-ms:10000}")
    public void processDueRetries() {
        Instant now = Instant.now();
        List<UUID> dueIds = eventRepository.findDueRetryIdsForUpdate(now, batchSize);

        if (dueIds.isEmpty()) {
            return;
        }

        eventRepository.markEventsClaimed(dueIds, EventStatus.PENDING, now);
        log.info("RetryScheduler claimed {} event(s) due for retry", dueIds.size());

        Runnable dispatch = () -> {
            for (UUID eventId : dueIds) {
                deliveryService.deliverAsync(eventId);
            }
        };

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatch.run();
                }
            });
        } else {
            dispatch.run();
        }
    }
}
