package com.hookpulse.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.InetAddress;
import java.net.UnknownHostException;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TargetUrlValidatorTest {

    private TargetUrlValidator validatorForIp(boolean allowPrivate, String ip) {
        return new TargetUrlValidator(allowPrivate, host -> new InetAddress[]{InetAddress.getByName(ip)});
    }

    @Test
    void allowsPublicIpAddress() {
        TargetUrlValidator validator = validatorForIp(false, "93.184.216.34");
        assertThatCode(() -> validator.validate("https://example.com/webhook"))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "127.0.0.1",
            "::1",
            "0.0.0.0",
            "10.0.0.5",
            "172.16.0.1",
            "192.168.1.10",
            "169.254.169.254",
            "100.64.0.1",
            "fd00::1"
    })
    void blocksPrivateAndReservedIpAddresses(String ip) {
        TargetUrlValidator validator = validatorForIp(false, ip);
        assertThatThrownBy(() -> validator.validate("https://internal.example/hook"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SSRF policy");
    }

    @Test
    void allowsPrivateAddressWhenOptInEnabled() {
        TargetUrlValidator validator = validatorForIp(true, "127.0.0.1");
        assertThatCode(() -> validator.validate("http://localhost:3000/webhook"))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsNonHttpSchemes() {
        TargetUrlValidator validator = validatorForIp(false, "93.184.216.34");
        assertThatThrownBy(() -> validator.validate("file:///etc/passwd"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("http or https");
    }

    @Test
    void rejectsUnresolvableHost() {
        TargetUrlValidator validator = new TargetUrlValidator(false, host -> {
            throw new UnknownHostException(host);
        });
        assertThatThrownBy(() -> validator.validate("https://nonexistent.invalid/hook"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Could not resolve");
    }
}
