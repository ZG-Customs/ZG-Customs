package hr.fer.zgcustoms.notifications;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class NotificationOutboxRepository {
    private static final int MAX_STORED_ERROR_LENGTH = 1000;

    public record OutboxNotification(
            long id,
            String deduplicationKey,
            String eventType,
            String recipientEmail,
            String subject,
            String htmlBody,
            String textBody,
            String status,
            int attemptCount,
            int maxAttempts,
            Instant nextAttemptAt,
            String providerMessageId,
            String lastError) {}

    private final JdbcClient db;

    public NotificationOutboxRepository(JdbcClient db) {
        this.db = db;
    }

    public Optional<Long> insertIfAbsent(
            String deduplicationKey,
            String eventType,
            String recipientEmail,
            String subject,
            String htmlBody,
            String textBody,
            int maxAttempts,
            Instant now) {
        OffsetDateTime ts = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
        return db.sql("""
                INSERT INTO email_notifications (
                    deduplication_key, event_type, recipient_email,
                    subject, html_body, text_body,
                    status, attempt_count, max_attempts,
                    next_attempt_at, created_at, updated_at
                )
                VALUES (?, ?, ?, ?, ?, ?, 'PENDING', 0, ?, ?, ?, ?)
                ON CONFLICT (deduplication_key) DO NOTHING
                RETURNING id
                """)
                .params(deduplicationKey, eventType, recipientEmail,
                        subject, htmlBody, textBody,
                        maxAttempts, ts, ts, ts)
                .query(Long.class)
                .optional();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<OutboxNotification> claimDueBatch(int limit, Instant now, Duration leaseDuration) {
        OffsetDateTime nowTs = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
        OffsetDateTime leaseUntil = OffsetDateTime.ofInstant(now.plus(leaseDuration), ZoneOffset.UTC);
        return db.sql("""
                WITH due AS (
                    SELECT id
                    FROM email_notifications
                    WHERE status IN ('PENDING', 'PROCESSING')
                      AND next_attempt_at <= ?
                    ORDER BY next_attempt_at ASC, id ASC
                    LIMIT ?
                    FOR UPDATE SKIP LOCKED
                )
                UPDATE email_notifications e
                SET status = 'PROCESSING',
                    next_attempt_at = ?,
                    updated_at = ?
                FROM due
                WHERE e.id = due.id
                RETURNING e.id, e.deduplication_key, e.event_type, e.recipient_email,
                          e.subject, e.html_body, e.text_body, e.status,
                          e.attempt_count, e.max_attempts, e.next_attempt_at,
                          e.provider_message_id, e.last_error
                """)
                .params(nowTs, limit, leaseUntil, nowTs)
                .query((rs, rowNum) -> new OutboxNotification(
                        rs.getLong("id"),
                        rs.getString("deduplication_key"),
                        rs.getString("event_type"),
                        rs.getString("recipient_email"),
                        rs.getString("subject"),
                        rs.getString("html_body"),
                        rs.getString("text_body"),
                        rs.getString("status"),
                        rs.getInt("attempt_count"),
                        rs.getInt("max_attempts"),
                        rs.getTimestamp("next_attempt_at").toInstant(),
                        rs.getString("provider_message_id"),
                        rs.getString("last_error")))
                .list();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markSent(long id, String providerMessageId, Instant now) {
        OffsetDateTime ts = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
        db.sql("""
                UPDATE email_notifications
                SET status = 'SENT',
                    provider_message_id = ?,
                    sent_at = ?,
                    last_error = NULL,
                    attempt_count = attempt_count + 1,
                    updated_at = ?
                WHERE id = ?
                """)
                .params(providerMessageId, ts, ts, id)
                .update();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(
            long id,
            int nextAttemptCount,
            int maxAttempts,
            boolean retryable,
            String errorMessage,
            Instant nextAttemptAt,
            Instant now) {
        OffsetDateTime nowTs = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
        OffsetDateTime nextTs = OffsetDateTime.ofInstant(nextAttemptAt, ZoneOffset.UTC);
        String truncatedError = truncate(errorMessage);
        boolean shouldRetry = retryable && nextAttemptCount < maxAttempts;
        String nextStatus = shouldRetry ? "PENDING" : "FAILED";

        db.sql("""
                UPDATE email_notifications
                SET status = ?,
                    attempt_count = ?,
                    last_error = ?,
                    next_attempt_at = ?,
                    updated_at = ?
                WHERE id = ?
                """)
                .params(nextStatus, nextAttemptCount, truncatedError, nextTs, nowTs, id)
                .update();
    }

    private static String truncate(String value) {
        if (value == null || value.isBlank()) {
            return "Unknown delivery error";
        }
        String cleaned = value.replaceAll("[\\r\\n\\t]+", " ").strip();
        return cleaned.length() > MAX_STORED_ERROR_LENGTH
                ? cleaned.substring(0, MAX_STORED_ERROR_LENGTH)
                : cleaned;
    }
}
