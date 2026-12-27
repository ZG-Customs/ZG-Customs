package hr.fer.zgcustoms.subscriptions;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "zgcustoms.stripe")
public class StripeProperties {
    private boolean enabled = false;
    private String secretKey = "";
    private String webhookSecret = "";
    private String priceId = "";
    private BigDecimal planAmount = new BigDecimal("49.00");
    private String planCurrency = "EUR";
    private String apiBaseUrl = "https://api.stripe.com";
    private String publicBaseUrl = "http://localhost:8088";
    private String checkoutSuccessPath = "/manager/subscription?checkout=success";
    private String checkoutCancelPath = "/manager/subscription?checkout=cancel";
    private String portalReturnPath = "/manager/subscription";
    private long webhookToleranceSeconds = 300;
    private int connectTimeoutMs = 5000;
    private int readTimeoutMs = 10000;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getSecretKey() {
        return secretKey;
    }

    public void setSecretKey(String secretKey) {
        this.secretKey = secretKey;
    }

    public String getWebhookSecret() {
        return webhookSecret;
    }

    public void setWebhookSecret(String webhookSecret) {
        this.webhookSecret = webhookSecret;
    }

    public String getPriceId() {
        return priceId;
    }

    public void setPriceId(String priceId) {
        this.priceId = priceId;
    }

    public BigDecimal getPlanAmount() {
        return planAmount;
    }

    public void setPlanAmount(BigDecimal planAmount) {
        this.planAmount = planAmount;
    }

    public String getPlanCurrency() {
        return planCurrency;
    }

    public void setPlanCurrency(String planCurrency) {
        this.planCurrency = planCurrency;
    }

    public String getApiBaseUrl() {
        return apiBaseUrl;
    }

    public void setApiBaseUrl(String apiBaseUrl) {
        this.apiBaseUrl = apiBaseUrl;
    }

    public String getPublicBaseUrl() {
        return publicBaseUrl;
    }

    public void setPublicBaseUrl(String publicBaseUrl) {
        this.publicBaseUrl = publicBaseUrl;
    }

    public String getCheckoutSuccessPath() {
        return checkoutSuccessPath;
    }

    public void setCheckoutSuccessPath(String checkoutSuccessPath) {
        this.checkoutSuccessPath = checkoutSuccessPath;
    }

    public String getCheckoutCancelPath() {
        return checkoutCancelPath;
    }

    public void setCheckoutCancelPath(String checkoutCancelPath) {
        this.checkoutCancelPath = checkoutCancelPath;
    }

    public String getPortalReturnPath() {
        return portalReturnPath;
    }

    public void setPortalReturnPath(String portalReturnPath) {
        this.portalReturnPath = portalReturnPath;
    }

    public long getWebhookToleranceSeconds() {
        return webhookToleranceSeconds;
    }

    public void setWebhookToleranceSeconds(long webhookToleranceSeconds) {
        this.webhookToleranceSeconds = webhookToleranceSeconds;
    }

    public int getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public void setConnectTimeoutMs(int connectTimeoutMs) {
        this.connectTimeoutMs = connectTimeoutMs;
    }

    public int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    public void setReadTimeoutMs(int readTimeoutMs) {
        this.readTimeoutMs = readTimeoutMs;
    }

    public boolean isCheckoutConfigured() {
        return enabled && hasText(secretKey) && hasText(priceId);
    }

    public boolean isPortalConfigured() {
        return enabled && hasText(secretKey);
    }

    public boolean isWebhookConfigured() {
        return hasText(webhookSecret);
    }

    public String resolvePublicUrl(String path) {
        String base = publicBaseUrl == null ? "http://localhost:8088" : publicBaseUrl.strip();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        String suffix = path == null ? "" : path.strip();
        if (suffix.startsWith("http://") || suffix.startsWith("https://")) {
            return suffix;
        }
        if (!suffix.startsWith("/")) {
            suffix = "/" + suffix;
        }
        return base + suffix;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
