package com.hookpulse.service;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class DeliveryServiceTest {

    private final DeliveryService deliveryService = new DeliveryService(null, null, null, null, null, null);

    @Test
    void computesExpectedExponentialBackoffSchedule() {
        assertThat(deliveryService.computeBackoffDelay(1)).isEqualTo(Duration.ofSeconds(30));
        assertThat(deliveryService.computeBackoffDelay(2)).isEqualTo(Duration.ofMinutes(2));
        assertThat(deliveryService.computeBackoffDelay(3)).isEqualTo(Duration.ofMinutes(10));
        assertThat(deliveryService.computeBackoffDelay(4)).isEqualTo(Duration.ofMinutes(30));
        assertThat(deliveryService.computeBackoffDelay(5)).isEqualTo(Duration.ofHours(1));
        assertThat(deliveryService.computeBackoffDelay(9)).isEqualTo(Duration.ofHours(1));
    }
}
