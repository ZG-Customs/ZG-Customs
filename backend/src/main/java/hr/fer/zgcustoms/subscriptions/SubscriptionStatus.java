package hr.fer.zgcustoms.subscriptions;

public enum SubscriptionStatus {
    ACTIVE,
    INACTIVE;

    public static SubscriptionStatus fromStripeStatus(String stripeStatus) {
        if (stripeStatus == null) {
            return INACTIVE;
        }
        return switch (stripeStatus.strip().toLowerCase()) {
            case "active", "trialing" -> ACTIVE;
            default -> INACTIVE;
        };
    }
}
