package hr.fer.zgcustoms.subscriptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sun.net.httpserver.HttpServer;
import hr.fer.zgcustoms.accounts.Accounts;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
@Transactional
@TestPropertySource(properties = {
    "spring.datasource.url=${TEST_DATABASE_URL:jdbc:postgresql://localhost:55432/zg_customs_test}",
    "spring.datasource.username=${TEST_DATABASE_USER:zg_customs_test}",
    "spring.datasource.password=${TEST_DATABASE_PASSWORD:test-only-password}",
    "zgcustoms.stripe.enabled=true",
    "zgcustoms.stripe.secret-key=sk_test_integration",
    "zgcustoms.stripe.webhook-secret=whsec_integration_secret",
    "zgcustoms.stripe.price-id=price_test_monthly_49",
    "zgcustoms.stripe.plan-amount=49.00",
    "zgcustoms.stripe.plan-currency=EUR",
    "zgcustoms.stripe.public-base-url=https://zgcustoms.example"
})
class SubscriptionIntegrationTests {
    private static final String WEBHOOK_SECRET = "whsec_integration_secret";
    private static HttpServer stripeServer;
    private static final AtomicInteger customerSequence = new AtomicInteger();

    @Autowired WebApplicationContext context;
    @Autowired Accounts accounts;
    @Autowired JdbcClient db;
    @Autowired SubscriptionEntitlementService entitlements;
    MockMvc mvc;

    @BeforeAll
    static void startStripeStub() throws IOException {
        stripeServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stripeServer.createContext("/v1/customers", exchange -> {
            int seq = customerSequence.incrementAndGet();
            respond(exchange, 200, "{\"id\":\"cus_test_" + seq + "\"}");
        });
        stripeServer.createContext("/v1/checkout/sessions", exchange ->
                respond(exchange, 200,
                        "{\"id\":\"cs_test_1\",\"url\":\"https://checkout.stripe.com/c/pay/cs_test_1\"}"));
        stripeServer.createContext("/v1/billing_portal/sessions", exchange ->
                respond(exchange, 200,
                        "{\"id\":\"bps_test_1\",\"url\":\"https://billing.stripe.com/p/session/bps_test_1\"}"));
        stripeServer.start();
    }

    @AfterAll
    static void stopStripeStub() {
        if (stripeServer != null) {
            stripeServer.stop(0);
        }
    }

    @DynamicPropertySource
    static void stripeApiUrl(DynamicPropertyRegistry registry) {
        registry.add("zgcustoms.stripe.api-base-url",
                () -> "http://127.0.0.1:" + stripeServer.getAddress().getPort());
    }

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void onlyAuthorizedWorkshopManagerCanViewOrManageSubscription() throws Exception {
        var manager = identity("sub-mgr-1");
        var otherManager = identity("sub-mgr-2");
        var owner = identity("sub-owner-1");
        var mechanic = identity("sub-mech-1");
        var admin = identity("sub-admin-1");

        long workshopId = createActiveWorkshop(manager, "Garage One");
        createActiveWorkshop(otherManager, "Garage Two");
        accounts.register(accounts.resolve(owner).id(), Accounts.Role.OWNER, Accounts.Status.ACTIVE, "Owner", null);
        accounts.register(accounts.resolve(mechanic).id(), Accounts.Role.MECHANIC, Accounts.Status.ACTIVE, "Mech", "Brakes");
        accounts.register(accounts.resolve(admin).id(), Accounts.Role.ADMIN, Accounts.Status.ACTIVE, "Admin", null);

        String base = "/api/workshops/" + workshopId + "/subscription";

        mvc.perform(get(base)).andExpect(status().isUnauthorized());
        mvc.perform(post(base + "/checkout-session").with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(post(base + "/checkout-session").with(oidcLogin().oidcUser(manager)))
                .andExpect(status().isForbidden());

        for (OidcUser unauthorized : List.of(otherManager, owner, mechanic, admin)) {
            mvc.perform(get(base).with(oidcLogin().oidcUser(unauthorized)))
                    .andExpect(status().isForbidden());
            mvc.perform(post(base + "/checkout-session").with(oidcLogin().oidcUser(unauthorized)).with(csrf()))
                    .andExpect(status().isForbidden());
            mvc.perform(post(base + "/portal-session").with(oidcLogin().oidcUser(unauthorized)).with(csrf()))
                    .andExpect(status().isForbidden());
        }

        mvc.perform(get(base).with(oidcLogin().oidcUser(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workshopId").value(workshopId))
                .andExpect(jsonPath("$.status").value("INACTIVE"))
                .andExpect(jsonPath("$.entitled").value(false))
                .andExpect(jsonPath("$.hasBillingAccount").value(false))
                .andExpect(jsonPath("$.plan.amount").value(49.0))
                .andExpect(jsonPath("$.plan.currency").value("EUR"))
                .andExpect(jsonPath("$.plan.interval").value("month"));

        mvc.perform(post(base + "/portal-session").with(oidcLogin().oidcUser(manager)).with(csrf()))
                .andExpect(status().isConflict());

        mvc.perform(post(base + "/checkout-session").with(oidcLogin().oidcUser(manager)).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sessionId").value("cs_test_1"))
                .andExpect(jsonPath("$.url").value("https://checkout.stripe.com/c/pay/cs_test_1"));

        // Creating a checkout session must NOT activate the subscription before Stripe confirms via webhook.
        mvc.perform(get(base).with(oidcLogin().oidcUser(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"))
                .andExpect(jsonPath("$.entitled").value(false))
                .andExpect(jsonPath("$.hasBillingAccount").value(true));
        assertThat(entitlements.hasActiveSubscription(workshopId)).isFalse();
        assertThatThrownBy(() -> entitlements.requireActiveSubscription(workshopId))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.PAYMENT_REQUIRED));

        mvc.perform(post(base + "/portal-session").with(oidcLogin().oidcUser(manager)).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.url").value("https://billing.stripe.com/p/session/bps_test_1"));
    }

    @Test
    void verifiedWebhookLifecycleHandlesActivationDuplicatesFailuresAndCancellation() throws Exception {
        var manager = identity("lifecycle-mgr");
        long workshopId = createActiveWorkshop(manager, "Lifecycle Garage");
        String base = "/api/workshops/" + workshopId + "/subscription";

        long now = Instant.now().getEpochSecond();

        String checkoutEvent = """
                {
                  "id": "evt_checkout_1",
                  "type": "checkout.session.completed",
                  "created": %d,
                  "data": {
                    "object": {
                      "id": "cs_test_1",
                      "mode": "subscription",
                      "customer": "cus_lifecycle_1",
                      "subscription": "sub_lifecycle_1",
                      "payment_status": "paid",
                      "client_reference_id": "%d",
                      "metadata": { "workshop_id": "%d" }
                    }
                  }
                }
                """.formatted(now - 20, workshopId, workshopId);

        // Missing or invalid signature must be rejected.
        mvc.perform(post("/api/webhooks/stripe")
                        .contentType("application/json")
                        .content(checkoutEvent))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/webhooks/stripe")
                        .contentType("application/json")
                        .header("Stripe-Signature", "t=" + now + ",v1=deadbeef")
                        .content(checkoutEvent))
                .andExpect(status().isBadRequest());
        assertThat(entitlements.hasActiveSubscription(workshopId)).isFalse();

        // Valid signed checkout.session.completed activates the subscription.
        postSignedWebhook(checkoutEvent, now)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.received").value(true))
                .andExpect(jsonPath("$.duplicate").value(false));

        assertThat(entitlements.hasActiveSubscription(workshopId)).isTrue();
        entitlements.requireActiveSubscription(workshopId);

        // Repeated delivery of the same event is safely ignored.
        postSignedWebhook(checkoutEvent, now)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.received").value(true))
                .andExpect(jsonPath("$.duplicate").value(true));

        // Active workshop cannot start a duplicate checkout session.
        mvc.perform(post(base + "/checkout-session").with(oidcLogin().oidcUser(manager)).with(csrf()))
                .andExpect(status().isConflict());

        // Subscription updated with cancel_at_period_end keeps ACTIVE until period end.
        long periodEnd = now + 2_592_000L;
        String updatedEvent = """
                {
                  "id": "evt_sub_updated_1",
                  "type": "customer.subscription.updated",
                  "created": %d,
                  "data": {
                    "object": {
                      "id": "sub_lifecycle_1",
                      "customer": "cus_lifecycle_1",
                      "status": "active",
                      "cancel_at_period_end": true,
                      "current_period_end": %d,
                      "items": { "data": [ { "price": { "id": "price_test_monthly_49" } } ] }
                    }
                  }
                }
                """.formatted(now - 10, periodEnd);
        postSignedWebhook(updatedEvent, now).andExpect(status().isOk());

        mvc.perform(get(base).with(oidcLogin().oidcUser(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.stripeStatus").value("active"))
                .andExpect(jsonPath("$.entitled").value(true))
                .andExpect(jsonPath("$.cancelAtPeriodEnd").value(true))
                .andExpect(jsonPath("$.currentPeriodEnd").value(Instant.ofEpochSecond(periodEnd).toString()));

        // Failed payment marks subscription INACTIVE (past_due) and revokes entitlement.
        String failedInvoiceEvent = """
                {
                  "id": "evt_invoice_failed_1",
                  "type": "invoice.payment_failed",
                  "created": %d,
                  "data": {
                    "object": {
                      "id": "in_failed_1",
                      "customer": "cus_lifecycle_1",
                      "subscription": "sub_lifecycle_1"
                    }
                  }
                }
                """.formatted(now - 5);
        postSignedWebhook(failedInvoiceEvent, now).andExpect(status().isOk());

        mvc.perform(get(base).with(oidcLogin().oidcUser(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"))
                .andExpect(jsonPath("$.stripeStatus").value("past_due"))
                .andExpect(jsonPath("$.entitled").value(false));
        assertThat(entitlements.hasActiveSubscription(workshopId)).isFalse();

        // Stale older invoice.paid event must not overwrite newer failed payment state.
        String stalePaidEvent = """
                {
                  "id": "evt_invoice_paid_stale",
                  "type": "invoice.paid",
                  "created": %d,
                  "data": {
                    "object": {
                      "id": "in_old_1",
                      "customer": "cus_lifecycle_1",
                      "subscription": "sub_lifecycle_1"
                    }
                  }
                }
                """.formatted(now - 15);
        postSignedWebhook(stalePaidEvent, now).andExpect(status().isOk());
        assertThat(entitlements.hasActiveSubscription(workshopId)).isFalse();

        // Newer invoice.paid restores ACTIVE status.
        String paidInvoiceEvent = """
                {
                  "id": "evt_invoice_paid_2",
                  "type": "invoice.paid",
                  "created": %d,
                  "data": {
                    "object": {
                      "id": "in_paid_2",
                      "customer": "cus_lifecycle_1",
                      "subscription": "sub_lifecycle_1",
                      "lines": { "data": [ { "period": { "end": %d } } ] }
                    }
                  }
                }
                """.formatted(now - 2, periodEnd + 2_592_000L);
        postSignedWebhook(paidInvoiceEvent, now).andExpect(status().isOk());
        assertThat(entitlements.hasActiveSubscription(workshopId)).isTrue();

        // Subscription deleted revokes entitlement permanently until re-subscribed.
        String deletedEvent = """
                {
                  "id": "evt_sub_deleted_1",
                  "type": "customer.subscription.deleted",
                  "created": %d,
                  "data": {
                    "object": {
                      "id": "sub_lifecycle_1",
                      "customer": "cus_lifecycle_1",
                      "status": "canceled"
                    }
                  }
                }
                """.formatted(now);
        postSignedWebhook(deletedEvent, now).andExpect(status().isOk());

        mvc.perform(get(base).with(oidcLogin().oidcUser(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"))
                .andExpect(jsonPath("$.stripeStatus").value("canceled"))
                .andExpect(jsonPath("$.entitled").value(false));
        assertThat(entitlements.hasActiveSubscription(workshopId)).isFalse();
    }

    @Test
    void vehicleOwnerUseRemainsFreeAndRawCardDetailsAreNotStored() throws Exception {
        var owner = identity("free-owner");
        accounts.register(accounts.resolve(owner).id(), Accounts.Role.OWNER, Accounts.Status.ACTIVE, "Owner", null);

        mvc.perform(post("/api/vehicles").with(oidcLogin().oidcUser(owner)).with(csrf())
                        .contentType("application/json")
                        .content("""
                                {
                                  "registration": "ZG-1234-AA",
                                  "make": "Volkswagen",
                                  "model": "Golf",
                                  "productionYear": 2021,
                                  "mileage": 42000
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.registration").value("ZG-1234-AA"));

        mvc.perform(get("/api/vehicles").with(oidcLogin().oidcUser(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        List<String> billingColumns = db.sql("""
                SELECT column_name
                FROM information_schema.columns
                WHERE table_schema = 'public'
                  AND table_name IN ('workshop_subscriptions', 'subscription_prices', 'stripe_webhook_events')
                """).query(String.class).list();
        assertThat(billingColumns).isNotEmpty();
        assertThat(billingColumns).noneMatch(col ->
                col.contains("card") || col.contains("pan") || col.contains("cvc")
                        || col.contains("cvv") || col.contains("exp"));
    }

    private org.springframework.test.web.servlet.ResultActions postSignedWebhook(String payload, long timestampSeconds)
            throws Exception {
        byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
        String signature = StripeWebhookVerifier.sign(WEBHOOK_SECRET, timestampSeconds, bytes);
        return mvc.perform(post("/api/webhooks/stripe")
                .contentType("application/json")
                .header("Stripe-Signature", signature)
                .content(bytes));
    }

    private long createActiveWorkshop(OidcUser manager, String workshopName) {
        long managerId = accounts.resolve(manager).id();
        accounts.register(managerId, Accounts.Role.MANAGER, Accounts.Status.ACTIVE, "Manager", null);
        return db.sql("""
                INSERT INTO workshops (manager_id, name, contact_details, status)
                VALUES (?, ?, 'Zagreb', 'ACTIVE')
                RETURNING id
                """).params(managerId, workshopName).query(Long.class).single();
    }

    private static OidcUser identity(String subject) {
        return new DefaultOidcUser(List.of(), OidcIdToken.withTokenValue("test")
                .issuer("https://identity.example")
                .subject(subject)
                .claim("email", subject + "@example.com")
                .claim("name", subject)
                .build());
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, int status, String json)
            throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
