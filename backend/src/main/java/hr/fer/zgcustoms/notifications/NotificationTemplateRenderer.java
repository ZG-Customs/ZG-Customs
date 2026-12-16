package hr.fer.zgcustoms.notifications;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

@Component
public class NotificationTemplateRenderer {
    public record RenderedNotification(
            String eventType,
            String subject,
            String htmlBody,
            String textBody) {}

    private record DetailRow(String label, String value) {}

    private final MailProperties properties;

    public NotificationTemplateRenderer(MailProperties properties) {
        this.properties = properties;
    }

    public RenderedNotification render(NotificationTemplate template) {
        Objects.requireNonNull(template, "template must not be null");
        String actionUrl = buildActionUrl(template.actionPath());

        return switch (template) {
            case NotificationTemplate.Welcome t -> build(
                    t.eventType(),
                    "Dobrodošli u ZG Customs",
                    "Dobrodošli u ZG Customs",
                    t.recipientName(),
                    "Vaš korisnički račun u sustavu ZG Customs je uspješno postavljen.",
                    details(
                            row("Uloga", t.roleLabel())),
                    "Otvori ZG Customs",
                    actionUrl);

            case NotificationTemplate.WorkshopApplicationDecision t -> build(
                    t.eventType(),
                    t.approved()
                            ? "Prijava autoservisa je odobrena: " + safeText(t.workshopName())
                            : "Prijava autoservisa je odbijena: " + safeText(t.workshopName()),
                    t.approved() ? "Prijava autoservisa je odobrena" : "Prijava autoservisa je odbijena",
                    t.recipientName(),
                    t.approved()
                            ? "Vaša prijava za registraciju autoservisa je odobrena i autoservis je sada aktivan."
                            : "Vaša prijava za registraciju autoservisa nije odobrena.",
                    details(
                            row("Autoservis", t.workshopName()),
                            row("Odluka", t.approved() ? "Odobreno" : "Odbijeno"),
                            row("Napomena", t.comment())),
                    "Pregledaj status prijave",
                    actionUrl);

            case NotificationTemplate.MembershipDecision t -> build(
                    t.eventType(),
                    "Odluka o članstvu u autoservisu: " + safeText(t.workshopName()),
                    "Odluka o članstvu u autoservisu",
                    t.recipientName(),
                    "Status vašeg članstva u autoservisu je ažuriran.",
                    details(
                            row("Autoservis", t.workshopName()),
                            row("Status članstva", t.decision()),
                            row("Napomena", t.comment())),
                    "Otvori moj profil",
                    actionUrl);

            case NotificationTemplate.BookingDecision t -> build(
                    t.eventType(),
                    "Odluka o rezervaciji (" + safeText(t.serviceReference()) + ")",
                    "Ažuriranje rezervacije termina",
                    t.recipientName(),
                    "Autoservis je obradio vaš zahtjev za termin servisa.",
                    details(
                            row("Autoservis", t.workshopName()),
                            row("Zahtjev", t.serviceReference()),
                            row("Vozilo", t.vehicleLabel()),
                            row("Usluga", t.serviceTypeName()),
                            row("Odluka", t.decision()),
                            row("Termin", t.scheduledAt()),
                            row("Komentar", t.comment())),
                    "Pregledaj rezervaciju",
                    actionUrl);

            case NotificationTemplate.AppointmentProposal t -> build(
                    t.eventType(),
                    "Predložen je novi termin servisa (" + safeText(t.serviceReference()) + ")",
                    "Prijedlog zamjenskog termina",
                    t.recipientName(),
                    "Autoservis je predložio zamjenski termin za vaš zahtjev. Molimo potvrdite ili odbijte prijedlog.",
                    details(
                            row("Autoservis", t.workshopName()),
                            row("Zahtjev", t.serviceReference()),
                            row("Vozilo", t.vehicleLabel()),
                            row("Predloženi termin", t.proposedAt()),
                            row("Komentar", t.comment())),
                    "Odgovori na prijedlog termina",
                    actionUrl);

            case NotificationTemplate.ServiceStatusUpdate t -> build(
                    t.eventType(),
                    "Promjena statusa servisa (" + safeText(t.serviceReference()) + "): " + safeText(t.newStatus()),
                    "Ažuriranje statusa servisa",
                    t.recipientName(),
                    "Status vašeg servisa je promijenjen.",
                    details(
                            row("Autoservis", t.workshopName()),
                            row("Servis", t.serviceReference()),
                            row("Vozilo", t.vehicleLabel()),
                            row("Novi status", t.newStatus()),
                            row("Komentar", t.comment())),
                    "Pregledaj detalje servisa",
                    actionUrl);

            case NotificationTemplate.AdditionalWorkQuotation t -> build(
                    t.eventType(),
                    "Ponuda dodatnih radova (" + safeText(t.serviceReference()) + ")",
                    "Nova ponuda dodatnih radova",
                    t.recipientName(),
                    "Serviser je predložio dodatne radove za vaše vozilo. Molimo pregledajte ponudu i donesite odluku.",
                    details(
                            row("Autoservis", t.workshopName()),
                            row("Servis", t.serviceReference()),
                            row("Vozilo", t.vehicleLabel()),
                            row("Opis radova", t.workDescription()),
                            row("Procijenjena cijena", t.estimatedCost())),
                    "Pregledaj i odluči o ponudi",
                    actionUrl);

            case NotificationTemplate.QuotationDecision t -> build(
                    t.eventType(),
                    (t.approved() ? "Odobrena" : "Odbijena") + " ponuda dodatnih radova (" + safeText(t.serviceReference()) + ")",
                    "Odluka vlasnika o dodatnim radovima",
                    t.recipientName(),
                    t.approved()
                            ? "Vlasnik vozila je prihvatio ponudu za dodatne radove."
                            : "Vlasnik vozila je odbio ponudu za dodatne radove.",
                    details(
                            row("Autoservis", t.workshopName()),
                            row("Servis", t.serviceReference()),
                            row("Vozilo", t.vehicleLabel()),
                            row("Odluka", t.approved() ? "Prihvaćeno" : "Odbijeno"),
                            row("Komentar", t.comment())),
                    "Otvori servisni nalog",
                    actionUrl);

            case NotificationTemplate.ServiceCompleted t -> build(
                    t.eventType(),
                    "Servis je završen (" + safeText(t.serviceReference()) + ")",
                    "Servis vašeg vozila je završen",
                    t.recipientName(),
                    "Radovi na vašem vozilu su završeni. Detalje, račun i ocjenu usluge možete pregledati u aplikaciji.",
                    details(
                            row("Autoservis", t.workshopName()),
                            row("Servis", t.serviceReference()),
                            row("Vozilo", t.vehicleLabel()),
                            row("Sažetak radova", t.summary()),
                            row("Konačni trošak", t.finalCost())),
                    "Pregledaj završeni servis",
                    actionUrl);
        };
    }

    String buildActionUrl(String actionPath) {
        String base = properties.normalizedPublicBaseUrl();
        if (actionPath == null || actionPath.isBlank()) {
            return base + "/";
        }
        String trimmed = actionPath.strip();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("//")) {
            throw new IllegalArgumentException("actionPath must be a relative application path");
        }
        return trimmed.startsWith("/") ? base + trimmed : base + "/" + trimmed;
    }

    private RenderedNotification build(
            String eventType,
            String subject,
            String heading,
            String recipientName,
            String intro,
            List<DetailRow> rows,
            String ctaLabel,
            String actionUrl) {
        String greetingName = hasText(recipientName) ? recipientName.strip() : "korisniče";

        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html lang=\"hr\"><head><meta charset=\"UTF-8\"></head>")
                .append("<body style=\"margin:0;padding:24px;background:#f4f6f8;font-family:Arial,Helvetica,sans-serif;color:#1f2937;\">")
                .append("<div style=\"max-width:600px;margin:0 auto;background:#ffffff;border:1px solid #e5e7eb;border-radius:8px;padding:24px;\">")
                .append("<h2 style=\"margin:0 0 16px;font-size:20px;color:#111827;\">")
                .append(escape(heading))
                .append("</h2>")
                .append("<p style=\"margin:0 0 12px;line-height:1.5;\">Poštovani/a ")
                .append(escape(greetingName))
                .append(",</p>")
                .append("<p style=\"margin:0 0 16px;line-height:1.5;\">")
                .append(escape(intro))
                .append("</p>");

        if (!rows.isEmpty()) {
            html.append("<table role=\"presentation\" style=\"width:100%;border-collapse:collapse;margin:0 0 20px;\">");
            for (DetailRow row : rows) {
                html.append("<tr>")
                        .append("<td style=\"padding:8px 12px;border-bottom:1px solid #e5e7eb;font-weight:600;width:38%;vertical-align:top;color:#374151;\">")
                        .append(escape(row.label()))
                        .append("</td>")
                        .append("<td style=\"padding:8px 12px;border-bottom:1px solid #e5e7eb;color:#111827;\">")
                        .append(escape(row.value()))
                        .append("</td>")
                        .append("</tr>");
            }
            html.append("</table>");
        }

        html.append("<p style=\"margin:0 0 20px;\">")
                .append("<a href=\"")
                .append(escape(actionUrl))
                .append("\" style=\"display:inline-block;padding:10px 18px;background:#1d4ed8;color:#ffffff;text-decoration:none;border-radius:6px;font-weight:600;\">")
                .append(escape(ctaLabel))
                .append("</a></p>")
                .append("<p style=\"margin:0;font-size:12px;color:#6b7280;line-height:1.5;\">")
                .append("Ako gumb ne radi, otvorite poveznicu u pregledniku: ")
                .append(escape(actionUrl))
                .append("</p>")
                .append("</div></body></html>");

        StringBuilder text = new StringBuilder();
        text.append(heading).append("\n\n")
                .append("Poštovani/a ").append(greetingName).append(",\n\n")
                .append(intro).append("\n\n");
        for (DetailRow row : rows) {
            text.append("- ").append(row.label()).append(": ").append(row.value()).append("\n");
        }
        if (!rows.isEmpty()) {
            text.append("\n");
        }
        text.append(ctaLabel).append(": ").append(actionUrl).append("\n");

        return new RenderedNotification(eventType, sanitizeSubject(subject), html.toString(), text.toString());
    }

    private static List<DetailRow> details(DetailRow... candidates) {
        List<DetailRow> result = new ArrayList<>();
        for (DetailRow row : candidates) {
            if (row != null) {
                result.add(row);
            }
        }
        return result;
    }

    private static DetailRow row(String label, String value) {
        return hasText(value) ? new DetailRow(label, value.strip()) : null;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String safeText(String value) {
        return hasText(value) ? value.strip() : "-";
    }

    private static String sanitizeSubject(String subject) {
        String cleaned = subject.replaceAll("[\\r\\n]+", " ").strip();
        return cleaned.length() > 255 ? cleaned.substring(0, 255) : cleaned;
    }

    private static String escape(String value) {
        return HtmlUtils.htmlEscape(value);
    }
}
