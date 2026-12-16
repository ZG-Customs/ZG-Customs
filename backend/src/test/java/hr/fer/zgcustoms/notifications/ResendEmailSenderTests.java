package hr.fer.zgcustoms.notifications;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ResendEmailSenderTests {
    private record Captured(String auth, String idempotencyKey, String body) {}

    private static HttpServer server;
    private static final List<Captured> requests = new CopyOnWriteArrayList<>();
    private static final AtomicInteger status = new AtomicInteger(200);
    private static final AtomicReference<String> responseBody = new AtomicReference<>("{\"id\":\"re_unit_1\"}");

    private ResendEmailSender sender;

    @BeforeAll
    static void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/emails", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            requests.add(new Captured(
                    exchange.getRequestHeaders().getFirst("Authorization"),
                    exchange.getRequestHeaders().getFirst("Idempotency-Key"),
                    body));
            byte[] bytes = responseBody.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status.get(), bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @BeforeEach
    void setUp() {
        requests.clear();
        status.set(200);
        responseBody.set("{\"id\":\"re_unit_1\"}");
        MailProperties properties = new MailProperties(
                true,
                "re_super_secret_token",
                "http://127.0.0.1:" + server.getAddress().getPort(),
                "ZG Customs <no-reply@zgcustoms.test>",
                "https://zgcustoms.duckdns.org",
                2000,
                5000,
                new MailProperties.Worker(false, 5000, 20, 5, 30, 300));
        sender = new ResendEmailSender(properties);
    }

    @Test
    void sendsExpectedResendPayloadAndHeaders() {
        EmailDeliveryResult result = sender.send(new EmailMessage(
                "dedup-key-1",
                "owner@example.com",
                "Test Subject",
                "<p>Hello</p>",
                "Hello"));

        assertThat(result).isEqualTo(new EmailDeliveryResult.Sent("re_unit_1"));
        assertThat(requests).hasSize(1);
        Captured req = requests.getFirst();
        assertThat(req.auth()).isEqualTo("Bearer re_super_secret_token");
        assertThat(req.idempotencyKey()).isEqualTo("dedup-key-1");
        assertThat(req.body())
                .contains("\"from\":\"ZG Customs <no-reply@zgcustoms.test>\"")
                .contains("\"to\":[\"owner@example.com\"]")
                .contains("\"subject\":\"Test Subject\"")
                .contains("\"html\":\"<p>Hello</p>\"")
                .contains("\"text\":\"Hello\"");
    }

    @Test
    void classifiesRateLimitAndServerErrorsAsRetryableAndRedactsApiKey() {
        status.set(503);
        responseBody.set("{\"message\":\"Error for re_super_secret_token\"}");

        EmailDeliveryResult result = sender.send(new EmailMessage(
                "dedup-key-503", "owner@example.com", "S", "<p>H</p>", "H"));

        assertThat(result).isInstanceOf(EmailDeliveryResult.Failed.class);
        var failed = (EmailDeliveryResult.Failed) result;
        assertThat(failed.retryable()).isTrue();
        assertThat(failed.errorMessage())
                .contains("503")
                .contains("[REDACTED]")
                .doesNotContain("re_super_secret_token");
    }

    @Test
    void classifiesClientErrorsAsPermanent() {
        status.set(422);
        responseBody.set("{\"message\":\"Domain not verified\"}");

        EmailDeliveryResult result = sender.send(new EmailMessage(
                "dedup-key-422", "owner@example.com", "S", "<p>H</p>", "H"));

        assertThat(result).isInstanceOf(EmailDeliveryResult.Failed.class);
        var failed = (EmailDeliveryResult.Failed) result;
        assertThat(failed.retryable()).isFalse();
        assertThat(failed.errorMessage()).contains("422");
    }
}
