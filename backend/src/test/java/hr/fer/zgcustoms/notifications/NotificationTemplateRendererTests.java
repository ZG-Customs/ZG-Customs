package hr.fer.zgcustoms.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

class NotificationTemplateRendererTests {
    private final MailProperties properties = new MailProperties(
            true,
            "re_test_key",
            "https://api.resend.com/",
            "ZG Customs <no-reply@zgcustoms.test>",
            "https://zgcustoms.duckdns.org///",
            5000,
            10000,
            new MailProperties.Worker(false, 5000, 20, 5, 30, 300));

    private final NotificationTemplateRenderer renderer = new NotificationTemplateRenderer(properties);

    @Test
    void rendersAllTemplatesWithRecipientContextAndActionLink() {
        List<NotificationTemplate> templates = List.of(
                new NotificationTemplate.Welcome("Ana Horvat", "Vlasnik vozila", "/dashboard"),
                new NotificationTemplate.WorkshopApplicationDecision("Marko Kovač", "Auto Marko", true, "Sve uredno.", "/manager"),
                new NotificationTemplate.MembershipDecision("Ivan Babić", "Auto Marko", "ACCEPTED", "Dobrodošli u tim.", "/mechanic"),
                new NotificationTemplate.BookingDecision("Ana Horvat", "Auto Marko", "BK-101", "ZG-1234-AB Golf", "Redovni servis", "CONFIRMED", "2026-12-20 09:00", "Vidimo se!", "/bookings/101"),
                new NotificationTemplate.AppointmentProposal("Ana Horvat", "Auto Marko", "BK-101", "ZG-1234-AB Golf", "2026-12-21 10:30", "Raniji termin je zauzet.", "/bookings/101"),
                new NotificationTemplate.ServiceStatusUpdate("Ana Horvat", "Auto Marko", "SRV-55", "ZG-1234-AB Golf", "IN_PROGRESS", "Zamjena filtera u tijeku.", "/services/55"),
                new NotificationTemplate.AdditionalWorkQuotation("Ana Horvat", "Auto Marko", "SRV-55", "ZG-1234-AB Golf", "Zamjena prednjih diskova", "180,00 EUR", "/services/55/offers"),
                new NotificationTemplate.QuotationDecision("Ivan Babić", "Auto Marko", "SRV-55", "ZG-1234-AB Golf", true, "Može, zamijenite.", "/mechanic/services/55"),
                new NotificationTemplate.ServiceCompleted("Ana Horvat", "Auto Marko", "SRV-55", "ZG-1234-AB Golf", "Redovni servis i kočnice", "260,00 EUR", "/services/55"));

        for (NotificationTemplate template : templates) {
            var rendered = renderer.render(template);
            assertThat(rendered.eventType()).isEqualTo(template.eventType());
            assertThat(rendered.subject()).isNotBlank();
            assertThat(rendered.htmlBody())
                    .contains(template.recipientName())
                    .contains("https://zgcustoms.duckdns.org" + template.actionPath());
            assertThat(rendered.textBody())
                    .contains(template.recipientName())
                    .contains("https://zgcustoms.duckdns.org" + template.actionPath());
        }
    }

    @Test
    void escapesHtmlInDynamicFields() {
        var rendered = renderer.render(new NotificationTemplate.ServiceStatusUpdate(
                "Ana <script>alert(1)</script>",
                "Auto <b>Marko</b>",
                "SRV-99",
                "ZG-999-AA",
                "IN_PROGRESS",
                "Napomena \"sa\" <tagom>",
                "/services/99"));

        assertThat(rendered.htmlBody())
                .doesNotContain("<script>")
                .doesNotContain("<b>Marko</b>")
                .contains("&lt;script&gt;alert(1)&lt;/script&gt;")
                .contains("Auto &lt;b&gt;Marko&lt;/b&gt;")
                .contains("https://zgcustoms.duckdns.org/services/99");
    }

    @Test
    void rejectsAbsoluteActionPathsToPreventOpenRedirects() {
        assertThatThrownBy(() -> renderer.render(new NotificationTemplate.Welcome(
                "Ana", "Vlasnik", "https://evil.example/phish")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> renderer.render(new NotificationTemplate.Welcome(
                "Ana", "Vlasnik", "//evil.example/phish")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void normalizesBaseUrlsAndReportsConfigurationState() {
        assertThat(properties.isDeliveryConfigured()).isTrue();
        assertThat(properties.normalizedApiBaseUrl()).isEqualTo("https://api.resend.com");
        assertThat(properties.normalizedPublicBaseUrl()).isEqualTo("https://zgcustoms.duckdns.org");

        var disabled = new MailProperties(false, "", "", "", "", 0, 0, null);
        assertThat(disabled.isDeliveryConfigured()).isFalse();
        assertThat(disabled.normalizedApiBaseUrl()).isEqualTo("https://api.resend.com");
        assertThat(disabled.normalizedPublicBaseUrl()).isEqualTo("http://localhost:8088");
    }
}
