package hr.fer.zgcustoms.notifications;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

@EnabledIfEnvironmentVariable(named = "RESEND_LIVE_TEST_TO", matches = ".+@.+")
class ResendLiveDeliverySmokeTest {

    @Test
    void deliversTestEmailToControlledInbox() {
        String apiKey = System.getenv("RESEND_API_KEY");
        String fromAddress = System.getenv("RESEND_FROM_ADDRESS");
        String recipient = System.getenv("RESEND_LIVE_TEST_TO");
        String publicBaseUrl = System.getenv().getOrDefault("APP_PUBLIC_URL", "https://zgcustoms.duckdns.org");

        assertThat(apiKey).as("RESEND_API_KEY must be set").isNotBlank();
        assertThat(fromAddress).as("RESEND_FROM_ADDRESS must be set").isNotBlank();

        MailProperties props = new MailProperties(
                true,
                apiKey,
                "https://api.resend.com",
                fromAddress,
                publicBaseUrl,
                5000,
                10000,
                new MailProperties.Worker(false, 5000, 20, 5, 30, 300));

        NotificationTemplateRenderer renderer = new NotificationTemplateRenderer(props);
        var rendered = renderer.render(new NotificationTemplate.ServiceStatusUpdate(
                "Ispitni korisnik",
                "ZG Customs Test Autoservis",
                "SRV-TEST-01",
                "ZG-0000-AA Test Vozilo",
                "U tijeku",
                "Automatska provjera dostave putem Resenda (AS08-01).",
                "/services/test"));

        ResendEmailSender sender = new ResendEmailSender(props);
        String dedupKey = "live-smoke:" + UUID.randomUUID();
        EmailMessage message = new EmailMessage(
                dedupKey,
                recipient,
                rendered.subject(),
                rendered.htmlBody(),
                rendered.textBody());

        EmailDeliveryResult first = sender.send(message);
        assertThat(first).isInstanceOf(EmailDeliveryResult.Sent.class);
        String firstId = ((EmailDeliveryResult.Sent) first).providerMessageId();
        assertThat(firstId).isNotBlank();

        // Resending with the same Idempotency-Key should return the same message ID without duplicate delivery.
        EmailDeliveryResult second = sender.send(message);
        assertThat(second).isInstanceOf(EmailDeliveryResult.Sent.class);
        assertThat(((EmailDeliveryResult.Sent) second).providerMessageId()).isEqualTo(firstId);
    }
}
