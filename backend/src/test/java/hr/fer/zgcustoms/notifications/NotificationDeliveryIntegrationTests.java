package hr.fer.zgcustoms.notifications;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@TestPropertySource(properties = {
        "spring.datasource.url=${TEST_DATABASE_URL:jdbc:postgresql://localhost:55432/zg_customs_test}",
        "spring.datasource.username=${TEST_DATABASE_USER:zg_customs_test}",
        "spring.datasource.password=${TEST_DATABASE_PASSWORD:test-only-password}",
        "zgcustoms.mail.enabled=true",
        "zgcustoms.mail.api-key=re_test_secret_12345",
        "zgcustoms.mail.from-address=ZG Customs <no-reply@zgcustoms.test>",
        "zgcustoms.mail.public-base-url=https://zgcustoms.duckdns.org",
        "zgcustoms.mail.worker.enabled=false",
        "zgcustoms.mail.worker.max-attempts=3",
        "zgcustoms.mail.worker.initial-backoff-seconds=1"
})
class NotificationDeliveryIntegrationTests {
    private record CapturedRequest(
            String authorization,
            String idempotencyKey,
            String body) {}

    private static HttpServer mockResendServer;
    private static final List<CapturedRequest> capturedRequests = new CopyOnWriteArrayList<>();
    private static final AtomicInteger nextStatus = new AtomicInteger(200);
    private static final AtomicReference<String> nextResponseBody = new AtomicReference<>("{\"id\":\"re_msg_001\"}");

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private NotificationOutboxWorker worker;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate tx;

    @BeforeAll
    static void startMockResend() throws IOException {
        mockResendServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        mockResendServer.createContext("/emails", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            capturedRequests.add(new CapturedRequest(
                    exchange.getRequestHeaders().getFirst("Authorization"),
                    exchange.getRequestHeaders().getFirst("Idempotency-Key"),
                    body));
            byte[] responseBytes = nextResponseBody.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(nextStatus.get(), responseBytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(responseBytes);
            }
        });
        mockResendServer.start();
    }

    @AfterAll
    static void stopMockResend() {
        if (mockResendServer != null) {
            mockResendServer.stop(0);
        }
    }

    @DynamicPropertySource
    static void registerResendBaseUrl(DynamicPropertyRegistry registry) {
        registry.add("zgcustoms.mail.api-base-url",
                () -> "http://127.0.0.1:" + mockResendServer.getAddress().getPort());
    }

    @BeforeEach
    void resetState() {
        capturedRequests.clear();
        nextStatus.set(200);
        nextResponseBody.set("{\"id\":\"re_msg_001\"}");
        jdbc.update("DELETE FROM email_notifications");
    }

    @Test
    void deliversNotificationViaResendWithContextAndActionLink() {
        Optional<Long> id = notificationService.enqueue(
                "service-status:55:in-progress",
                "owner@example.com",
                new NotificationTemplate.ServiceStatusUpdate(
                        "Ana Horvat",
                        "Auto Servis Zagreb",
                        "SRV-55",
                        "ZG-1234-AB VW Golf",
                        "U tijeku",
                        "Zamjena ulja i filtera je započela.",
                        "/services/55"));

        assertThat(id).isPresent();
        assertThat(worker.processPendingBatch()).isEqualTo(1);
        assertThat(capturedRequests).hasSize(1);

        CapturedRequest req = capturedRequests.getFirst();
        assertThat(req.authorization()).isEqualTo("Bearer re_test_secret_12345");
        assertThat(req.idempotencyKey()).isEqualTo("service-status:55:in-progress");
        assertThat(req.body())
                .contains("ZG Customs <no-reply@zgcustoms.test>")
                .contains("owner@example.com")
                .contains("Auto Servis Zagreb")
                .contains("SRV-55")
                .contains("https://zgcustoms.duckdns.org/services/55");

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT status, attempt_count, provider_message_id, last_error, sent_at FROM email_notifications WHERE id = ?",
                id.get());
        assertThat(row.get("status")).isEqualTo("SENT");
        assertThat(row.get("attempt_count")).isEqualTo(1);
        assertThat(row.get("provider_message_id")).isEqualTo("re_msg_001");
        assertThat(row.get("last_error")).isNull();
        assertThat(row.get("sent_at")).isNotNull();

        // Subsequent poll does not resend an already sent notification.
        assertThat(worker.processPendingBatch()).isZero();
        assertThat(capturedRequests).hasSize(1);
    }

    @Test
    void deliveryFailureDoesNotRollBackBusinessOperationAndRetriesSafelyWithoutDuplicates() {
        String issuer = "https://issuer.test/mail-isolation";
        String subject = "mail-isolation-user";
        jdbc.update("DELETE FROM users WHERE oidc_issuer = ? AND oidc_subject = ?", issuer, subject);

        Long notificationId = tx.execute(status -> {
            jdbc.update("""
                    INSERT INTO users (name, email, oidc_issuer, oidc_subject, status)
                    VALUES ('Test Owner', 'owner@example.com', ?, ?, 'ACTIVE')
                    """, issuer, subject);
            return notificationService.enqueue(
                    "welcome:" + subject,
                    "owner@example.com",
                    new NotificationTemplate.Welcome("Test Owner", "Vlasnik vozila", "/dashboard"))
                    .orElseThrow();
        });

        // Simulate transient Resend 503 failure that echoes the secret key.
        nextStatus.set(503);
        nextResponseBody.set("{\"message\":\"Temporary outage for re_test_secret_12345\"}");

        assertThat(worker.processPendingBatch()).isEqualTo(1);

        // Business row remains committed.
        Long userCount = jdbc.queryForObject(
                "SELECT count(*) FROM users WHERE oidc_issuer = ? AND oidc_subject = ?",
                Long.class, issuer, subject);
        assertThat(userCount).isEqualTo(1L);

        // Outbox row records sanitized error and schedules retry.
        Map<String, Object> failedRow = jdbc.queryForMap(
                "SELECT status, attempt_count, last_error FROM email_notifications WHERE id = ?",
                notificationId);
        assertThat(failedRow.get("status")).isEqualTo("PENDING");
        assertThat(failedRow.get("attempt_count")).isEqualTo(1);
        assertThat((String) failedRow.get("last_error"))
                .contains("503")
                .contains("[REDACTED]")
                .doesNotContain("re_test_secret_12345");

        // Make row immediately due and let Resend succeed on retry.
        jdbc.update("UPDATE email_notifications SET next_attempt_at = now() - interval '1 second' WHERE id = ?",
                notificationId);
        nextStatus.set(200);
        nextResponseBody.set("{\"id\":\"re_msg_retry_ok\"}");

        assertThat(worker.processPendingBatch()).isEqualTo(1);
        assertThat(capturedRequests).hasSize(2);
        assertThat(capturedRequests.get(0).idempotencyKey())
                .isEqualTo(capturedRequests.get(1).idempotencyKey())
                .isEqualTo("welcome:" + subject);

        Map<String, Object> sentRow = jdbc.queryForMap(
                "SELECT status, attempt_count, provider_message_id, last_error FROM email_notifications WHERE id = ?",
                notificationId);
        assertThat(sentRow.get("status")).isEqualTo("SENT");
        assertThat(sentRow.get("attempt_count")).isEqualTo(2);
        assertThat(sentRow.get("provider_message_id")).isEqualTo("re_msg_retry_ok");
        assertThat(sentRow.get("last_error")).isNull();

        jdbc.update("DELETE FROM users WHERE oidc_issuer = ? AND oidc_subject = ?", issuer, subject);
    }

    @Test
    void duplicateDeduplicationKeyDoesNotCreateSecondNotification() {
        var template = new NotificationTemplate.Welcome("Ana", "Vlasnik", "/");
        Optional<Long> first = notificationService.enqueue("welcome:user-42", "ana@example.com", template);
        Optional<Long> second = notificationService.enqueue("welcome:user-42", "ana@example.com", template);

        assertThat(first).isPresent();
        assertThat(second).isEmpty();
        assertThat(worker.processPendingBatch()).isEqualTo(1);
        assertThat(capturedRequests).hasSize(1);
    }

    @Test
    void permanentClientErrorMarksNotificationFailedWithoutRetrying() {
        nextStatus.set(422);
        nextResponseBody.set("{\"message\":\"Invalid from domain\"}");

        Long id = notificationService.enqueue(
                "booking-decision:99",
                "owner@example.com",
                new NotificationTemplate.BookingDecision(
                        "Ana", "Auto Marko", "BK-99", "ZG-111-AA", "Dijagnostika",
                        "CONFIRMED", "2026-12-22 08:00", null, "/bookings/99"))
                .orElseThrow();

        assertThat(worker.processPendingBatch()).isEqualTo(1);
        assertThat(worker.processPendingBatch()).isZero();
        assertThat(capturedRequests).hasSize(1);

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT status, attempt_count, last_error FROM email_notifications WHERE id = ?",
                id);
        assertThat(row.get("status")).isEqualTo("FAILED");
        assertThat(row.get("attempt_count")).isEqualTo(1);
        assertThat((String) row.get("last_error")).contains("422");
    }

    @Test
    void missingRecipientEmailIsSkippedSafely() {
        Optional<Long> result = notificationService.enqueue(
                "welcome:no-email",
                "   ",
                new NotificationTemplate.Welcome("No Email User", "Vlasnik", "/"));

        assertThat(result).isEmpty();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM email_notifications", Long.class)).isZero();
    }
}
