package hr.fer.zgcustoms.notifications;

public interface EmailSender {
    EmailDeliveryResult send(EmailMessage message);
}
