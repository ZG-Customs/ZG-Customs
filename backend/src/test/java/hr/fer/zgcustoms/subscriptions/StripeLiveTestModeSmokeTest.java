package hr.fer.zgcustoms.subscriptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class StripeLiveTestModeSmokeTest {
    @Test
    void createsCustomerAndSubscriptionCheckoutSessionInStripeTestMode() {
        String secretKey = System.getenv("STRIPE_SECRET_KEY");
        String priceId = System.getenv("STRIPE_PRICE_ID");
        assumeTrue(secretKey != null && secretKey.startsWith("sk_test_"),
                "Set STRIPE_SECRET_KEY=sk_test_... to run Stripe live test-mode smoke test");
        assumeTrue(priceId != null && !priceId.isBlank(),
                "Set STRIPE_PRICE_ID=price_... to run Stripe live test-mode smoke test");

        var properties = new StripeProperties();
        properties.setEnabled(true);
        properties.setSecretKey(secretKey);
        properties.setPriceId(priceId);

        var gateway = new HttpStripeGateway(properties);
        String customerId = gateway.createCustomer(
                999999L,
                "ZG Customs Smoke Test Workshop",
                "smoke-test@example.com",
                "smoke-customer-" + UUID.randomUUID());
        assertThat(customerId).startsWith("cus_");

        var session = gateway.createCheckoutSession(new StripeGateway.CheckoutSessionRequest(
                999999L,
                customerId,
                priceId,
                "http://localhost:8088/manager/subscription?checkout=success",
                "http://localhost:8088/manager/subscription?checkout=cancel",
                "smoke-checkout-" + UUID.randomUUID()));

        assertThat(session.sessionId()).startsWith("cs_test_");
        assertThat(session.url()).startsWith("https://checkout.stripe.com/");
    }
}
