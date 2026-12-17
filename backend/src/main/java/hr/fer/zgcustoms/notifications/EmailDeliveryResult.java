package hr.fer.zgcustoms.notifications;

public sealed interface EmailDeliveryResult {
    record Sent(String providerMessageId) implements EmailDeliveryResult {}

    record Failed(String errorMessage, boolean retryable) implements EmailDeliveryResult {}
}
