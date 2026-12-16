package hr.fer.zgcustoms.notifications;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class NotificationOutboxWorker {
    private static final Logger log = LoggerFactory.getLogger(NotificationOutboxWorker.class);
    private static final long MAX_BACKOFF_SECONDS = 3600;

    private final NotificationOutboxRepository repository;
    private final EmailSender emailSender;
    private final MailProperties properties;
    private final Clock clock;

    public NotificationOutboxWorker(
            NotificationOutboxRepository repository,
            EmailSender emailSender,
            MailProperties properties,
            Clock clock) {
        this.repository = repository;
        this.emailSender = emailSender;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${zgcustoms.mail.worker.poll-delay-ms:5000}")
    public void poll() {
        processPendingBatch();
    }

    public int processPendingBatch() {
        if (!properties.enabled()) {
            return 0;
        }

        Instant now = clock.instant();
        List<NotificationOutboxRepository.OutboxNotification> batch = repository.claimDueBatch(
                properties.worker().batchSize(),
                now,
                Duration.ofSeconds(properties.worker().leaseSeconds()));

        for (NotificationOutboxRepository.OutboxNotification item : batch) {
            deliver(item);
        }
        return batch.size();
    }

    private void deliver(NotificationOutboxRepository.OutboxNotification item) {
        EmailMessage message = new EmailMessage(
                item.deduplicationKey(),
                item.recipientEmail(),
                item.subject(),
                item.htmlBody(),
                item.textBody());

        EmailDeliveryResult result;
        try {
            result = emailSender.send(message);
        } catch (RuntimeException ex) {
            log.warn("Unexpected error sending notification id={} key={}",
                    item.id(), item.deduplicationKey(), ex);
            result = new EmailDeliveryResult.Failed(
                    "Unexpected sender error: " + ex.getClass().getSimpleName(),
                    true);
        }

        Instant finishedAt = clock.instant();
        switch (result) {
            case EmailDeliveryResult.Sent sent -> repository.markSent(item.id(), sent.providerMessageId(), finishedAt);
            case EmailDeliveryResult.Failed failed -> {
                int nextAttemptCount = item.attemptCount() + 1;
                Duration backoff = computeBackoff(item.attemptCount());
                repository.recordFailure(
                        item.id(),
                        nextAttemptCount,
                        item.maxAttempts(),
                        failed.retryable(),
                        failed.errorMessage(),
                        finishedAt.plus(backoff),
                        finishedAt);
            }
        }
    }

    Duration computeBackoff(int previousAttempts) {
        long base = properties.worker().initialBackoffSeconds();
        int shift = Math.min(Math.max(previousAttempts, 0), 10);
        long delaySeconds = Math.min(base << shift, MAX_BACKOFF_SECONDS);
        return Duration.ofSeconds(delaySeconds);
    }
}
