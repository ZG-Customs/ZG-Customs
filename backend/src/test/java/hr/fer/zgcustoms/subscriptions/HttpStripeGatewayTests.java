package hr.fer.zgcustoms.subscriptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HttpStripeGatewayTests {
    private record Captured(String path, String auth, String idempotencyKey, String body) {}

    private HttpServer server;
    private HttpStripeGateway gateway;
    private final AtomicReference<Captured> captured = new AtomicReference<>();

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/customers", exchange -> {
            record(exchange);
            respond(exchange, 200, "{\"id\":\"cus_test_123\"}");
        });
        server.createContext("/v1/checkout/sessions", exchange -> {
            record(exchange);
            respond(exchange, 200, "{\"id\":\"cs_test_123\",\"url\":\"https://checkout.stripe.com/c/pay/cs_test_123\"}");
        });
        server.createContext("/v1/billing_portal/sessions", exchange -> {
            record(exchange);
            respond(exchange, 200, "{\"id\":\"bps_test_123\",\"url\":\"https://billing.stripe.com/p/session/bps_test_123\"}");
        });
        server.start();

        var properties = new StripeProperties();
        properties.setEnabled(true);
        properties.setSecretKey("sk_test_local");
        properties.setApiBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        gateway = new HttpStripeGateway(properties);
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void createsCustomerWithWorkshopMetadataAndAuthHeader() {
        String customerId = gateway.createCustomer(42L, "Auto Centar", "manager@example.com", "idem-cust-42");

        assertThat(customerId).isEqualTo("cus_test_123");
        assertThat(captured.get().auth()).isEqualTo("Bearer sk_test_local");
        assertThat(captured.get().idempotencyKey()).isEqualTo("idem-cust-42");
        assertThat(captured.get().body())
                .contains("metadata%5Bworkshop_id%5D=42")
                .contains("email=manager%40example.com");
    }

    @Test
    void createsSubscriptionCheckoutSession() {
        var result = gateway.createCheckoutSession(new StripeGateway.CheckoutSessionRequest(
                42L,
                "cus_test_123",
                "price_monthly_eur",
                "https://zg.example/manager/subscription?checkout=success",
                "https://zg.example/manager/subscription?checkout=cancel",
                "idem-checkout-42"));

        assertThat(result.sessionId()).isEqualTo("cs_test_123");
        assertThat(result.url()).isEqualTo("https://checkout.stripe.com/c/pay/cs_test_123");
        assertThat(captured.get().body())
                .contains("mode=subscription")
                .contains("customer=cus_test_123")
                .contains("line_items%5B0%5D%5Bprice%5D=price_monthly_eur")
                .contains("client_reference_id=42")
                .contains("subscription_data%5Bmetadata%5D%5Bworkshop_id%5D=42");
    }

    @Test
    void createsBillingPortalSession() {
        var result = gateway.createBillingPortalSession(
                "cus_test_123", "https://zg.example/manager/subscription", "idem-portal-42");

        assertThat(result.sessionId()).isEqualTo("bps_test_123");
        assertThat(result.url()).isEqualTo("https://billing.stripe.com/p/session/bps_test_123");
        assertThat(captured.get().body())
                .contains("customer=cus_test_123")
                .contains("return_url=https%3A%2F%2Fzg.example%2Fmanager%2Fsubscription");
    }

    @Test
    void wrapsStripeHttpErrors() {
        server.removeContext("/v1/customers");
        server.createContext("/v1/customers", exchange -> {
            record(exchange);
            respond(exchange, 402, "{\"error\":{\"message\":\"Card declined\"}}");
        });

        assertThatThrownBy(() -> gateway.createCustomer(1L, "Test", "a@b.com", "idem-err"))
                .isInstanceOf(StripeApiException.class)
                .satisfies(ex -> assertThat(((StripeApiException) ex).getStatusCode()).isEqualTo(402));
    }

    private void record(com.sun.net.httpserver.HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        captured.set(new Captured(
                exchange.getRequestURI().getPath(),
                exchange.getRequestHeaders().getFirst("Authorization"),
                exchange.getRequestHeaders().getFirst("Idempotency-Key"),
                body));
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
