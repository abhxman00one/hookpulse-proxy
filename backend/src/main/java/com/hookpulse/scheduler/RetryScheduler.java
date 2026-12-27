package com.hookpulse.scheduler;

import com.hookpulse.entity.EventStatus;
import com.hookpulse.entity.WebhookEvent;
import com.hookpulse.repository.WebhookEventRepository;
import com.hookpulse.service.DeliveryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class RetryScheduler {

    private final WebhookEventRepository eventRepository;
    private final DeliveryService deliveryService;

    @Scheduled(fixedDelayString = "${hookpulse.retry.poll-interval-ms:10000}")
    public void processDueRetries() {
        List<WebhookEvent> dueEvents = eventRepository
                .findTop50ByStatusAndNextRetryAtLessThanEqualOrderByNextRetryAtAsc(
                        EventStatus.RETRYING,
                        Instant.now()
                );

        if (dueEvents.isEmpty()) {
            return;
        }

        log.info("RetryScheduler picked up {} event(s) due for retry", dueEvents.size());
        for (WebhookEvent event : dueEvents) {
            deliveryService.deliverAsync(event.getId());
        }
    }
}
