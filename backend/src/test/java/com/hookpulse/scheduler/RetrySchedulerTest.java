package com.hookpulse.scheduler;

import com.hookpulse.entity.EventStatus;
import com.hookpulse.repository.WebhookEventRepository;
import com.hookpulse.service.DeliveryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RetrySchedulerTest {

    @Mock
    private WebhookEventRepository eventRepository;

    @Mock
    private DeliveryService deliveryService;

    @InjectMocks
    private RetryScheduler retryScheduler;

    @Test
    void doesNothingWhenNoEventsAreDue() {
        when(eventRepository.findDueRetryIdsForUpdate(any(Instant.class), anyInt()))
                .thenReturn(List.of());

        retryScheduler.processDueRetries();

        verify(eventRepository, never()).markEventsClaimed(any(), any(), any());
        verify(deliveryService, never()).deliverAsync(any());
    }

    @Test
    void claimsAndDispatchesDueEvents() {
        UUID id1 = UUID.randomUUID();
        UUID id2 = UUID.randomUUID();
        when(eventRepository.findDueRetryIdsForUpdate(any(Instant.class), eq(50)))
                .thenReturn(List.of(id1, id2));

        retryScheduler.processDueRetries();

        verify(eventRepository).markEventsClaimed(eq(List.of(id1, id2)), eq(EventStatus.PENDING), any(Instant.class));
        verify(deliveryService).deliverAsync(id1);
        verify(deliveryService).deliverAsync(id2);
    }
}
