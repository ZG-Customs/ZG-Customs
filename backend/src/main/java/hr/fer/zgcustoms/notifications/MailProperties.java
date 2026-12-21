package hr.fer.zgcustoms.notifications;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "zgcustoms.mail")
public record MailProperties(
        boolean enabled,
        String apiKey,
        String apiBaseUrl,
        String fromAddress,
        String publicBaseUrl,
        long connectTimeoutMs,
        long readTimeoutMs,
        Worker worker) {

    public record Worker(
            boolean enabled,
            long pollDelayMs,
            int batchSize,
            int maxAttempts,
            long initialBackoffSeconds,
            long leaseSeconds) {
        public Worker {
            if (pollDelayMs <= 0) {
                pollDelayMs = 5000;
            }
            if (batchSize <= 0) {
                batchSize = 20;
            }
            if (maxAttempts <= 0) {
                maxAttempts = 5;
            }
            if (initialBackoffSeconds <= 0) {
                initialBackoffSeconds = 30;
            }
            if (leaseSeconds <= 0) {
                leaseSeconds = 300;
            }
        }
    }

    public MailProperties {
        if (connectTimeoutMs <= 0) {
            connectTimeoutMs = 5000;
        }
        if (readTimeoutMs <= 0) {
            readTimeoutMs = 10000;
        }
        if (worker == null) {
            worker = new Worker(true, 5000, 20, 5, 30, 300);
        }
    }

    public boolean isDeliveryConfigured() {
        return enabled
                && apiKey != null && !apiKey.isBlank()
                && fromAddress != null && !fromAddress.isBlank();
    }

    public String normalizedApiBaseUrl() {
        String base = (apiBaseUrl == null || apiBaseUrl.isBlank())
                ? "https://api.resend.com"
                : apiBaseUrl.strip();
        return stripTrailingSlashes(base);
    }

    public String normalizedPublicBaseUrl() {
        String base = (publicBaseUrl == null || publicBaseUrl.isBlank())
                ? "http://localhost:8088"
                : publicBaseUrl.strip();
        return stripTrailingSlashes(base);
    }

    public Duration connectTimeout() {
        return Duration.ofMillis(connectTimeoutMs);
    }

    public Duration readTimeout() {
        return Duration.ofMillis(readTimeoutMs);
    }

    private static String stripTrailingSlashes(String value) {
        int end = value.length();
        while (end > 0 && value.charAt(end - 1) == '/') {
            end--;
        }
        return value.substring(0, end);
    }
}
