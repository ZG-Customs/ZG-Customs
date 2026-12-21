package hr.fer.zgcustoms.subscriptions;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class StripeWebhookVerifierTests {
    private static final String SECRET = "whsec_test_secret_value";
    private static final Instant NOW = Instant.ofEpochSecond(1_750_000_000L);

    @Test
    void acceptsValidSignatureWithinTolerance() {
        var verifier = verifier(300);
        byte[] payload = "{\"id\":\"evt_1\",\"type\":\"invoice.paid\"}".getBytes(StandardCharsets.UTF_8);
        String header = StripeWebhookVerifier.sign(SECRET, NOW.getEpochSecond() - 60, payload);

        assertThat(verifier.verify(payload, header)).isTrue();
    }

    @Test
    void acceptsRotatedSignatureListWhenOneMatches() {
        var verifier = verifier(300);
        byte[] payload = "{\"id\":\"evt_2\"}".getBytes(StandardCharsets.UTF_8);
        String valid = StripeWebhookVerifier.sign(SECRET, NOW.getEpochSecond(), payload);
        String header = valid + ",v1=0000000000000000000000000000000000000000000000000000000000000000";

        assertThat(verifier.verify(payload, header)).isTrue();
    }

    @Test
    void rejectsTamperedPayloadOrWrongSecretOrExpiredTimestamp() {
        var verifier = verifier(300);
        byte[] payload = "{\"id\":\"evt_3\",\"type\":\"invoice.paid\"}".getBytes(StandardCharsets.UTF_8);
        String validHeader = StripeWebhookVerifier.sign(SECRET, NOW.getEpochSecond(), payload);

        byte[] tampered = "{\"id\":\"evt_3\",\"type\":\"invoice.payment_failed\"}".getBytes(StandardCharsets.UTF_8);
        assertThat(verifier.verify(tampered, validHeader)).isFalse();

        String wrongSecretHeader = StripeWebhookVerifier.sign("whsec_wrong", NOW.getEpochSecond(), payload);
        assertThat(verifier.verify(payload, wrongSecretHeader)).isFalse();

        String expiredHeader = StripeWebhookVerifier.sign(SECRET, NOW.getEpochSecond() - 301, payload);
        assertThat(verifier.verify(payload, expiredHeader)).isFalse();

        assertThat(verifier.verify(payload, null)).isFalse();
        assertThat(verifier.verify(payload, "t=invalid,v1=abcd")).isFalse();
    }

    private static StripeWebhookVerifier verifier(long toleranceSeconds) {
        var properties = new StripeProperties();
        properties.setWebhookSecret(SECRET);
        properties.setWebhookToleranceSeconds(toleranceSeconds);
        return new StripeWebhookVerifier(properties, Clock.fixed(NOW, ZoneOffset.UTC));
    }
}
