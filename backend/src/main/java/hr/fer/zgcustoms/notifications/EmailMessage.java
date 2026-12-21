package hr.fer.zgcustoms.notifications;

public record EmailMessage(
        String deduplicationKey,
        String recipientEmail,
        String subject,
        String htmlBody,
        String textBody) {
}
