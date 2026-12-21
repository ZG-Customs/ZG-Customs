package hr.fer.zgcustoms.subscriptions;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

@Component
public class StripeWebhookVerifier {
    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final HexFormat HEX = HexFormat.of();

    private final StripeProperties properties;
    private final Clock clock;

    public StripeWebhookVerifier(StripeProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public boolean verify(byte[] rawPayload, String signatureHeader) {
        if (rawPayload == null || signatureHeader == null || signatureHeader.isBlank()) {
            return false;
        }
        String secret = properties.getWebhookSecret();
        if (secret == null || secret.isBlank()) {
            return false;
        }

        Long timestamp = null;
        List<String> signatures = new ArrayList<>();
        for (String part : signatureHeader.split(",")) {
            String trimmed = part.strip();
            int equals = trimmed.indexOf('=');
            if (equals <= 0 || equals == trimmed.length() - 1) {
                continue;
            }
            String key = trimmed.substring(0, equals).strip();
            String value = trimmed.substring(equals + 1).strip();
            if ("t".equals(key)) {
                try {
                    timestamp = Long.parseLong(value);
                } catch (NumberFormatException ex) {
                    return false;
                }
            } else if ("v1".equals(key)) {
                signatures.add(value);
            }
        }

        if (timestamp == null || signatures.isEmpty()) {
            return false;
        }

        long tolerance = properties.getWebhookToleranceSeconds();
        if (tolerance > 0) {
            long nowSeconds = clock.instant().getEpochSecond();
            if (Math.abs(nowSeconds - timestamp) > tolerance) {
                return false;
            }
        }

        byte[] expected = computeSignature(secret.strip(), timestamp, rawPayload);
        for (String candidate : signatures) {
            byte[] provided = decodeHex(candidate);
            if (provided != null && MessageDigest.isEqual(expected, provided)) {
                return true;
            }
        }
        return false;
    }

    public static String sign(String webhookSecret, long timestampSeconds, byte[] rawPayload) {
        byte[] digest = computeSignature(webhookSecret, timestampSeconds, rawPayload);
        return "t=" + timestampSeconds + ",v1=" + HEX.formatHex(digest);
    }

    private static byte[] computeSignature(String secret, long timestampSeconds, byte[] rawPayload) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
            mac.update((timestampSeconds + ".").getBytes(StandardCharsets.UTF_8));
            mac.update(rawPayload);
            return mac.doFinal();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to compute Stripe webhook HMAC", ex);
        }
    }

    private static byte[] decodeHex(String hex) {
        if (hex == null || (hex.length() & 1) != 0) {
            return null;
        }
        try {
            return HEX.parseHex(hex);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
