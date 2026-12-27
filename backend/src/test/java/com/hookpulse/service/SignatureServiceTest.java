package com.hookpulse.service;

import org.junit.jupiter.api.Test;

import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SignatureServiceTest {

    private final SignatureService signatureService = new SignatureService();
    private final HexFormat hex = HexFormat.of();

    @Test
    void skipsVerificationWhenNoSecretConfigured() {
        SignatureService.VerificationResult result =
                signatureService.verify(null, "{\"a\":1}", Map.of());

        assertThat(result.required()).isFalse();
        assertThat(result.valid()).isTrue();
        assertThat(result.provider()).isNull();
    }

    @Test
    void verifiesValidStripeSignature() {
        String secret = "whsec_test_secret";
        String payload = "{\"id\":\"evt_1\"}";
        String ts = "1735300000";
        String sigHex = hex.formatHex(signatureService.computeHmacSha256(secret, ts + "." + payload));

        SignatureService.VerificationResult result = signatureService.verify(
                secret,
                payload,
                Map.of("Stripe-Signature", "t=" + ts + ",v1=" + sigHex)
        );

        assertThat(result.required()).isTrue();
        assertThat(result.valid()).isTrue();
        assertThat(result.provider()).isEqualTo("stripe");
    }

    @Test
    void rejectsTamperedStripeSignature() {
        SignatureService.VerificationResult result = signatureService.verify(
                "whsec_test_secret",
                "{\"id\":\"evt_1\"}",
                Map.of("X-Stripe-Signature", "t=1735300000,v1=deadbeef")
        );

        assertThat(result.required()).isTrue();
        assertThat(result.valid()).isFalse();
        assertThat(result.provider()).isEqualTo("stripe");
    }

    @Test
    void verifiesValidRazorpaySignature() {
        String secret = "rzp_secret";
        String payload = "{\"event\":\"payment.captured\"}";
        String sigHex = hex.formatHex(signatureService.computeHmacSha256(secret, payload));

        SignatureService.VerificationResult result = signatureService.verify(
                secret,
                payload,
                Map.of("X-Razorpay-Signature", sigHex)
        );

        assertThat(result.required()).isTrue();
        assertThat(result.valid()).isTrue();
        assertThat(result.provider()).isEqualTo("razorpay");
    }

    @Test
    void verifiesValidGithubSignature() {
        String secret = "gh_secret";
        String payload = "{\"action\":\"opened\"}";
        String sigHex = hex.formatHex(signatureService.computeHmacSha256(secret, payload));

        SignatureService.VerificationResult result = signatureService.verify(
                secret,
                payload,
                Map.of("X-Hub-Signature-256", "sha256=" + sigHex)
        );

        assertThat(result.required()).isTrue();
        assertThat(result.valid()).isTrue();
        assertThat(result.provider()).isEqualTo("github");
    }

    @Test
    void verifiesValidWiseBase64Signature() {
        String secret = "wise_secret";
        String payload = "{\"event_type\":\"transfers#state-change\"}";
        String sigB64 = Base64.getEncoder().encodeToString(signatureService.computeHmacSha256(secret, payload));

        SignatureService.VerificationResult result = signatureService.verify(
                secret,
                payload,
                Map.of("X-Wise-Signature", sigB64)
        );

        assertThat(result.required()).isTrue();
        assertThat(result.valid()).isTrue();
        assertThat(result.provider()).isEqualTo("wise");
    }

    @Test
    void rejectsMissingSignatureHeaderWhenSecretIsSet() {
        SignatureService.VerificationResult result = signatureService.verify(
                "my_secret",
                "{\"ok\":true}",
                Map.of("Content-Type", "application/json")
        );

        assertThat(result.required()).isTrue();
        assertThat(result.valid()).isFalse();
        assertThat(result.reason()).isEqualTo("Missing required signature header");
    }
}
