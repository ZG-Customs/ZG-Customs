package hr.fer.zgcustoms.subscriptions;

import java.net.http.HttpClient;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class HttpStripeGateway implements StripeGateway {
    private static final Logger log = LoggerFactory.getLogger(HttpStripeGateway.class);

    private record StripeIdResponse(String id) {}

    private record StripeSessionResponse(String id, String url) {}

    private final StripeProperties properties;
    private final RestClient restClient;

    public HttpStripeGateway(StripeProperties properties) {
        this.properties = properties;
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getConnectTimeoutMs()))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofMillis(properties.getReadTimeoutMs()));
        this.restClient = RestClient.builder()
                .baseUrl(properties.getApiBaseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public String createCustomer(long workshopId, String workshopName, String managerEmail, String idempotencyKey) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        if (workshopName != null && !workshopName.isBlank()) {
            form.add("name", workshopName);
        }
        if (managerEmail != null && !managerEmail.isBlank()) {
            form.add("email", managerEmail);
        }
        form.add("metadata[workshop_id]", String.valueOf(workshopId));

        StripeIdResponse response = postForm("/v1/customers", form, idempotencyKey, StripeIdResponse.class);
        if (response == null || response.id() == null || response.id().isBlank()) {
            throw new StripeApiException("Stripe customer creation returned an empty identifier", 502);
        }
        return response.id();
    }

    @Override
    public SessionResult createCheckoutSession(CheckoutSessionRequest request) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("mode", "subscription");
        form.add("customer", request.stripeCustomerId());
        form.add("line_items[0][price]", request.stripePriceId());
        form.add("line_items[0][quantity]", "1");
        form.add("success_url", request.successUrl());
        form.add("cancel_url", request.cancelUrl());
        form.add("client_reference_id", String.valueOf(request.workshopId()));
        form.add("metadata[workshop_id]", String.valueOf(request.workshopId()));
        form.add("subscription_data[metadata][workshop_id]", String.valueOf(request.workshopId()));

        StripeSessionResponse response = postForm(
                "/v1/checkout/sessions", form, request.idempotencyKey(), StripeSessionResponse.class);
        if (response == null || response.id() == null || response.id().isBlank()
                || response.url() == null || response.url().isBlank()) {
            throw new StripeApiException("Stripe checkout session returned an empty URL", 502);
        }
        return new SessionResult(response.id(), response.url());
    }

    @Override
    public SessionResult createBillingPortalSession(String stripeCustomerId, String returnUrl, String idempotencyKey) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("customer", stripeCustomerId);
        form.add("return_url", returnUrl);

        StripeSessionResponse response = postForm(
                "/v1/billing_portal/sessions", form, idempotencyKey, StripeSessionResponse.class);
        if (response == null || response.id() == null || response.id().isBlank()
                || response.url() == null || response.url().isBlank()) {
            throw new StripeApiException("Stripe billing portal session returned an empty URL", 502);
        }
        return new SessionResult(response.id(), response.url());
    }

    private <T> T postForm(String path, MultiValueMap<String, String> form, String idempotencyKey, Class<T> type) {
        String secretKey = properties.getSecretKey();
        if (secretKey == null || secretKey.isBlank()) {
            throw new StripeApiException("Stripe secret key is not configured", 503);
        }
        try {
            RestClient.RequestBodySpec spec = restClient.post()
                    .uri(path)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + secretKey.strip())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED);
            if (idempotencyKey != null && !idempotencyKey.isBlank()) {
                spec = spec.header("Idempotency-Key", idempotencyKey);
            }
            return spec.body(form).retrieve().body(type);
        } catch (RestClientResponseException ex) {
            log.warn("Stripe API call {} failed with HTTP {}", path, ex.getStatusCode().value());
            throw new StripeApiException("Stripe API request failed", ex.getStatusCode().value(), ex);
        } catch (RestClientException ex) {
            log.warn("Stripe API call {} failed due to transport error: {}", path, ex.getMessage());
            throw new StripeApiException("Stripe API is unreachable", 502, ex);
        }
    }
}
