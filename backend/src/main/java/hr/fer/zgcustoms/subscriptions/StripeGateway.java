package hr.fer.zgcustoms.subscriptions;

public interface StripeGateway {
    record CheckoutSessionRequest(
            long workshopId,
            String stripeCustomerId,
            String stripePriceId,
            String successUrl,
            String cancelUrl,
            String idempotencyKey) {}

    record SessionResult(String sessionId, String url) {}

    String createCustomer(long workshopId, String workshopName, String managerEmail, String idempotencyKey);

    SessionResult createCheckoutSession(CheckoutSessionRequest request);

    SessionResult createBillingPortalSession(String stripeCustomerId, String returnUrl, String idempotencyKey);
}
