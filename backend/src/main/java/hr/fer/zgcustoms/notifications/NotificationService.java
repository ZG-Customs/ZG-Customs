package hr.fer.zgcustoms.notifications;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final int MAX_DEDUPLICATION_KEY_LENGTH = 200;

    private final NotificationOutboxRepository repository;
    private final NotificationTemplateRenderer renderer;
    private final MailProperties properties;
    private final Clock clock;

    public NotificationService(
            NotificationOutboxRepository repository,
            NotificationTemplateRenderer renderer,
            MailProperties properties,
            Clock clock) {
        this.repository = repository;
        this.renderer = renderer;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public Optional<Long> enqueue(
            String deduplicationKey,
            String recipientEmail,
            NotificationTemplate template) {
        Objects.requireNonNull(template, "template must not be null");
        if (deduplicationKey == null || deduplicationKey.isBlank()) {
            throw new IllegalArgumentException("deduplicationKey must not be blank");
        }
        String normalizedKey = deduplicationKey.strip();
        if (normalizedKey.length() > MAX_DEDUPLICATION_KEY_LENGTH) {
            throw new IllegalArgumentException("deduplicationKey exceeds maximum length of " + MAX_DEDUPLICATION_KEY_LENGTH);
        }

        if (recipientEmail == null || recipientEmail.isBlank() || !isPlausibleEmail(recipientEmail.strip())) {
            log.warn("Skipping email notification key={} event={} because recipient email is missing or invalid",
                    normalizedKey, template.eventType());
            return Optional.empty();
        }

        NotificationTemplateRenderer.RenderedNotification rendered = renderer.render(template);
        return repository.insertIfAbsent(
                normalizedKey,
                rendered.eventType(),
                recipientEmail.strip(),
                rendered.subject(),
                rendered.htmlBody(),
                rendered.textBody(),
                properties.worker().maxAttempts(),
                clock.instant());
    }

    private static boolean isPlausibleEmail(String email) {
        int at = email.indexOf('@');
        return at > 0 && at < email.length() - 1 && !email.contains(" ") && email.length() <= 255;
    }
}
