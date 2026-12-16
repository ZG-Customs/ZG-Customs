package hr.fer.zgcustoms.notifications;

import java.net.http.HttpClient;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class ResendEmailSender implements EmailSender {
    private static final Logger log = LoggerFactory.getLogger(ResendEmailSender.class);
    private static final int MAX_ERROR_LENGTH = 500;

    private record ResendEmailRequest(
            String from,
            List<String> to,
            String subject,
            String html,
            String text) {}

    private record ResendEmailResponse(String id) {}

    private final MailProperties properties;
    private final RestClient restClient;

    public ResendEmailSender(MailProperties properties) {
        this.properties = properties;
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.readTimeout());
        this.restClient = RestClient.builder()
                .baseUrl(properties.normalizedApiBaseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public EmailDeliveryResult send(EmailMessage message) {
        if (!properties.enabled()) {
            return new EmailDeliveryResult.Failed("Email delivery is disabled.", true);
        }
        if (!properties.isDeliveryConfigured()) {
            return new EmailDeliveryResult.Failed(
                    "Resend configuration is incomplete (RESEND_API_KEY and RESEND_FROM_ADDRESS are required).",
                    false);
        }

        ResendEmailRequest payload = new ResendEmailRequest(
                properties.fromAddress().strip(),
                List.of(message.recipientEmail().strip()),
                message.subject(),
                message.htmlBody(),
                message.textBody());

        try {
            ResendEmailResponse response = restClient.post()
                    .uri("/emails")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey().strip())
                    .header("Idempotency-Key", message.deduplicationKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(ResendEmailResponse.class);

            if (response == null || response.id() == null || response.id().isBlank()) {
                return new EmailDeliveryResult.Failed("Resend returned an empty message id.", true);
            }
            return new EmailDeliveryResult.Sent(response.id().strip());
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            boolean retryable = status == 429 || status >= 500;
            String error = sanitize("Resend HTTP " + status + ": " + ex.getResponseBodyAsString());
            log.warn("Resend delivery failed for key={} status={} retryable={}",
                    message.deduplicationKey(), status, retryable);
            return new EmailDeliveryResult.Failed(error, retryable);
        } catch (RestClientException ex) {
            String error = sanitize("Resend request error: " + ex.getMessage());
            log.warn("Resend request failed for key={}: {}", message.deduplicationKey(), error);
            return new EmailDeliveryResult.Failed(error, true);
        }
    }

    private String sanitize(String raw) {
        if (raw == null || raw.isBlank()) {
            return "Unknown email delivery error";
        }
        String sanitized = raw;
        if (properties.apiKey() != null && !properties.apiKey().isBlank()) {
            sanitized = sanitized.replace(properties.apiKey().strip(), "[REDACTED]");
        }
        sanitized = sanitized.replaceAll("[\\r\\n\\t]+", " ").strip();
        if (sanitized.length() > MAX_ERROR_LENGTH) {
            return sanitized.substring(0, MAX_ERROR_LENGTH);
        }
        return sanitized;
    }
}
