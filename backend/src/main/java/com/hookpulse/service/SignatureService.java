package com.hookpulse.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;

@Slf4j
@Service
public class SignatureService {

    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final HexFormat HEX = HexFormat.of();

    public VerificationResult verify(String secret, String rawPayload, Map<String, String> headers) {
        if (secret == null || secret.isBlank()) {
            return VerificationResult.skipped();
        }

        String payload = rawPayload == null ? "" : rawPayload;

        // 1. Stripe: Stripe-Signature / X-Stripe-Signature -> t=timestamp,v1=hex
        String stripeSig = findHeader(headers, "stripe-signature", "x-stripe-signature");
        if (stripeSig != null) {
            boolean valid = verifyStripe(secret, payload, stripeSig);
            return new VerificationResult(true, valid, "stripe", valid ? null : "Invalid Stripe HMAC signature");
        }

        // 2. Razorpay: X-Razorpay-Signature -> hex HMAC-SHA256(rawPayload)
        String razorpaySig = findHeader(headers, "x-razorpay-signature");
        if (razorpaySig != null) {
            boolean valid = verifyHexHmac(secret, payload, razorpaySig.trim());
            return new VerificationResult(true, valid, "razorpay", valid ? null : "Invalid Razorpay HMAC signature");
        }

        // 3. GitHub: X-Hub-Signature-256 -> sha256=hex
        String githubSig = findHeader(headers, "x-hub-signature-256");
        if (githubSig != null) {
            String trimmed = githubSig.trim();
            String hexPart = trimmed.startsWith("sha256=") ? trimmed.substring(7) : trimmed;
            boolean valid = verifyHexHmac(secret, payload, hexPart);
            return new VerificationResult(true, valid, "github", valid ? null : "Invalid GitHub HMAC signature");
        }

        // 4. Wise / Generic: X-Wise-Signature, X-Signature-SHA256, X-HookPulse-Signature (hex or base64)
        String wiseSig = findHeader(headers, "x-wise-signature");
        if (wiseSig != null) {
            boolean valid = verifyHexOrBase64Hmac(secret, payload, wiseSig.trim());
            return new VerificationResult(true, valid, "wise", valid ? null : "Invalid Wise HMAC signature");
        }

        String genericSig = findHeader(headers, "x-signature-sha256", "x-hookpulse-signature");
        if (genericSig != null) {
            String trimmed = genericSig.trim();
            String normalized = trimmed.startsWith("sha256=") ? trimmed.substring(7) : trimmed;
            boolean valid = verifyHexOrBase64Hmac(secret, payload, normalized);
            return new VerificationResult(true, valid, "hmac-sha256", valid ? null : "Invalid HMAC-SHA256 signature");
        }

        return new VerificationResult(true, false, "unknown", "Missing required signature header");
    }

    private boolean verifyStripe(String secret, String rawPayload, String headerValue) {
        String timestamp = null;
        StringBuilder v1Candidates = new StringBuilder();
        for (String part : headerValue.split(",")) {
            String[] kv = part.trim().split("=", 2);
            if (kv.length != 2) {
                continue;
            }
            String key = kv[0].trim();
            String val = kv[1].trim();
            if ("t".equals(key)) {
                timestamp = val;
            } else if ("v1".equals(key)) {
                if (!v1Candidates.isEmpty()) {
                    v1Candidates.append(',');
                }
                v1Candidates.append(val);
            }
        }
        if (timestamp == null || timestamp.isBlank() || v1Candidates.isEmpty()) {
            return false;
        }
        String signedPayload = timestamp + "." + rawPayload;
        byte[] expected = computeHmacSha256(secret, signedPayload);
        String expectedHex = HEX.formatHex(expected);
        for (String candidate : v1Candidates.toString().split(",")) {
            if (constantTimeEquals(expectedHex, candidate.toLowerCase())) {
                return true;
            }
        }
        return false;
    }

    private boolean verifyHexHmac(String secret, String rawPayload, String providedHex) {
        byte[] expected = computeHmacSha256(secret, rawPayload);
        String expectedHex = HEX.formatHex(expected);
        return constantTimeEquals(expectedHex, providedHex.toLowerCase());
    }

    private boolean verifyHexOrBase64Hmac(String secret, String rawPayload, String provided) {
        byte[] expected = computeHmacSha256(secret, rawPayload);
        String expectedHex = HEX.formatHex(expected);
        if (constantTimeEquals(expectedHex, provided.toLowerCase())) {
            return true;
        }
        String expectedBase64 = Base64.getEncoder().encodeToString(expected);
        return constantTimeEquals(expectedBase64, provided);
    }

    byte[] computeHmacSha256(String secret, String message) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            SecretKeySpec keySpec = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256);
            mac.init(keySpec);
            return mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256 signature", ex);
        }
    }

    private boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8)
        );
    }

    private String findHeader(Map<String, String> headers, String... names) {
        if (headers == null || headers.isEmpty()) {
            return null;
        }
        for (String target : names) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(target)
                        && entry.getValue() != null && !entry.getValue().isBlank()) {
                    return entry.getValue();
                }
            }
        }
        return null;
    }

    public record VerificationResult(
            boolean required,
            boolean valid,
            String provider,
            String reason
    ) {
        public static VerificationResult skipped() {
            return new VerificationResult(false, true, null, null);
        }
    }
}
