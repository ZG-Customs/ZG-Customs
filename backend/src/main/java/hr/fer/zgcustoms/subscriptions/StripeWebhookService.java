package hr.fer.zgcustoms.subscriptions;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class StripeWebhookService {
    private static final Logger log = LoggerFactory.getLogger(StripeWebhookService.class);

    public record WebhookResponse(boolean received, boolean duplicate) {}

    private final StripeProperties properties;
    private final StripeWebhookVerifier verifier;
    private final WorkshopSubscriptionRepository repository;
    private final ObjectMapper objectMapper;

    public StripeWebhookService(
            StripeProperties properties,
            StripeWebhookVerifier verifier,
            WorkshopSubscriptionRepository repository,
            ObjectMapper objectMapper) {
        this.properties = properties;
        this.verifier = verifier;
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public WebhookResponse handleWebhook(byte[] rawPayload, String signatureHeader) {
        if (!properties.isWebhookConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Stripe webhook is not configured");
        }
        if (rawPayload == null || rawPayload.length == 0 || !verifier.verify(rawPayload, signatureHeader)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid Stripe webhook signature");
        }

        JsonNode event;
        try {
            event = objectMapper.readTree(new String(rawPayload, StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Malformed Stripe webhook payload");
        }

        String eventId = text(event, "id");
        String eventType = text(event, "type");
        JsonNode dataObject = event.path("data").path("object");
        if (eventId == null || eventType == null || dataObject.isMissingNode() || !dataObject.isObject()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Incomplete Stripe webhook event");
        }

        Instant eventCreatedAt = epochSeconds(event, "created");
        Long workshopId = resolveWorkshopId(eventType, dataObject);

        boolean inserted = repository.recordWebhookEventIfNew(eventId, eventType, workshopId, eventCreatedAt);
        if (!inserted) {
            return new WebhookResponse(true, true);
        }

        if (workshopId == null) {
            log.info("Ignoring Stripe event {} ({}) because no matching workshop was found", eventId, eventType);
            return new WebhookResponse(true, false);
        }

        var existing = repository.findByWorkshopId(workshopId, true).orElse(null);
        if (existing != null && eventCreatedAt != null && existing.lastEventCreatedAt() != null
                && eventCreatedAt.isBefore(existing.lastEventCreatedAt())) {
            log.info("Skipping stale Stripe event {} ({}) for workshop {}", eventId, eventType, workshopId);
            return new WebhookResponse(true, false);
        }

        switch (eventType) {
            case "checkout.session.completed" -> handleCheckoutCompleted(workshopId, dataObject, eventCreatedAt);
            case "customer.subscription.created", "customer.subscription.updated" ->
                    handleSubscriptionUpsert(workshopId, dataObject, eventCreatedAt);
            case "customer.subscription.deleted" ->
                    handleSubscriptionDeleted(workshopId, dataObject, eventCreatedAt);
            case "invoice.paid", "invoice.payment_succeeded" ->
                    handleInvoicePaid(workshopId, dataObject, eventCreatedAt);
            case "invoice.payment_failed" ->
                    handleInvoicePaymentFailed(workshopId, dataObject, eventCreatedAt);
            default -> log.debug("Recorded unhandled Stripe event {} ({})", eventId, eventType);
        }

        return new WebhookResponse(true, false);
    }

    private void handleCheckoutCompleted(long workshopId, JsonNode session, Instant eventCreatedAt) {
        String mode = text(session, "mode");
        if (!"subscription".equalsIgnoreCase(mode)) {
            return;
        }
        String customerId = extractId(session.get("customer"));
        String subscriptionId = extractId(session.get("subscription"));
        String paymentStatus = text(session, "payment_status");
        boolean paid = "paid".equalsIgnoreCase(paymentStatus) || "no_payment_required".equalsIgnoreCase(paymentStatus);

        SubscriptionStatus status = paid ? SubscriptionStatus.ACTIVE : SubscriptionStatus.INACTIVE;
        String stripeStatus = paid ? "active" : "incomplete";

        repository.upsertLifecycleState(
                workshopId,
                null,
                customerId,
                subscriptionId,
                null,
                status,
                stripeStatus,
                false,
                null,
                eventCreatedAt);
    }

    private void handleSubscriptionUpsert(long workshopId, JsonNode subscription, Instant eventCreatedAt) {
        String subscriptionId = text(subscription, "id");
        String customerId = extractId(subscription.get("customer"));
        String stripeStatus = text(subscription, "status");
        if (stripeStatus == null) {
            stripeStatus = "incomplete";
        }
        SubscriptionStatus status = SubscriptionStatus.fromStripeStatus(stripeStatus);
        Boolean cancelAtPeriodEnd = subscription.has("cancel_at_period_end")
                ? subscription.path("cancel_at_period_end").asBoolean(false)
                : null;
        Instant periodEnd = extractSubscriptionPeriodEnd(subscription);
        String priceId = extractSubscriptionPriceId(subscription);
        Long planPriceId = repository.findPlanPriceIdByStripePriceId(priceId).orElse(null);

        repository.upsertLifecycleState(
                workshopId,
                planPriceId,
                customerId,
                subscriptionId,
                priceId,
                status,
                stripeStatus.strip().toLowerCase(),
                cancelAtPeriodEnd,
                periodEnd,
                eventCreatedAt);
    }

    private void handleSubscriptionDeleted(long workshopId, JsonNode subscription, Instant eventCreatedAt) {
        String subscriptionId = text(subscription, "id");
        String customerId = extractId(subscription.get("customer"));
        Instant periodEnd = extractSubscriptionPeriodEnd(subscription);
        String priceId = extractSubscriptionPriceId(subscription);
        Long planPriceId = repository.findPlanPriceIdByStripePriceId(priceId).orElse(null);

        repository.upsertLifecycleState(
                workshopId,
                planPriceId,
                customerId,
                subscriptionId,
                priceId,
                SubscriptionStatus.INACTIVE,
                "canceled",
                false,
                periodEnd,
                eventCreatedAt);
    }

    private void handleInvoicePaid(long workshopId, JsonNode invoice, Instant eventCreatedAt) {
        String customerId = extractId(invoice.get("customer"));
        String subscriptionId = extractInvoiceSubscriptionId(invoice);
        Instant periodEnd = extractInvoicePeriodEnd(invoice);
        String priceId = extractInvoicePriceId(invoice);
        Long planPriceId = repository.findPlanPriceIdByStripePriceId(priceId).orElse(null);

        repository.upsertLifecycleState(
                workshopId,
                planPriceId,
                customerId,
                subscriptionId,
                priceId,
                SubscriptionStatus.ACTIVE,
                "active",
                null,
                periodEnd,
                eventCreatedAt);
    }

    private void handleInvoicePaymentFailed(long workshopId, JsonNode invoice, Instant eventCreatedAt) {
        String customerId = extractId(invoice.get("customer"));
        String subscriptionId = extractInvoiceSubscriptionId(invoice);

        repository.upsertLifecycleState(
                workshopId,
                null,
                customerId,
                subscriptionId,
                null,
                SubscriptionStatus.INACTIVE,
                "past_due",
                null,
                null,
                eventCreatedAt);
    }

    private Long resolveWorkshopId(String eventType, JsonNode dataObject) {
        Long fromMetadata = parseLong(text(dataObject.path("metadata"), "workshop_id"));
        if (fromMetadata == null && "checkout.session.completed".equals(eventType)) {
            fromMetadata = parseLong(text(dataObject, "client_reference_id"));
        }
        if (fromMetadata == null) {
            fromMetadata = parseLong(text(
                    dataObject.path("parent").path("subscription_details").path("metadata"), "workshop_id"));
        }
        if (fromMetadata != null && repository.workshopExists(fromMetadata)) {
            return fromMetadata;
        }

        String subscriptionId = eventType.startsWith("customer.subscription.")
                ? text(dataObject, "id")
                : ("checkout.session.completed".equals(eventType)
                        ? extractId(dataObject.get("subscription"))
                        : extractInvoiceSubscriptionId(dataObject));
        Optional<Long> bySubscription = repository.findWorkshopIdByStripeSubscriptionId(subscriptionId);
        if (bySubscription.isPresent()) {
            return bySubscription.get();
        }

        String customerId = extractId(dataObject.get("customer"));
        return repository.findWorkshopIdByStripeCustomerId(customerId).orElse(null);
    }

    private static Instant extractSubscriptionPeriodEnd(JsonNode subscription) {
        Instant topLevel = epochSeconds(subscription, "current_period_end");
        if (topLevel != null) {
            return topLevel;
        }
        JsonNode items = subscription.path("items").path("data");
        if (items.isArray() && !items.isEmpty()) {
            return epochSeconds(items.get(0), "current_period_end");
        }
        return null;
    }

    private static String extractSubscriptionPriceId(JsonNode subscription) {
        JsonNode items = subscription.path("items").path("data");
        if (items.isArray() && !items.isEmpty()) {
            String priceId = text(items.get(0).path("price"), "id");
            if (priceId != null) {
                return priceId;
            }
        }
        return text(subscription.path("plan"), "id");
    }

    private static String extractInvoiceSubscriptionId(JsonNode invoice) {
        String direct = extractId(invoice.get("subscription"));
        if (direct != null) {
            return direct;
        }
        return extractId(invoice.path("parent").path("subscription_details").get("subscription"));
    }

    private static Instant extractInvoicePeriodEnd(JsonNode invoice) {
        JsonNode lines = invoice.path("lines").path("data");
        if (lines.isArray() && !lines.isEmpty()) {
            Instant lineEnd = epochSeconds(lines.get(0).path("period"), "end");
            if (lineEnd != null) {
                return lineEnd;
            }
        }
        return epochSeconds(invoice, "period_end");
    }

    private static String extractInvoicePriceId(JsonNode invoice) {
        JsonNode lines = invoice.path("lines").path("data");
        if (lines.isArray() && !lines.isEmpty()) {
            JsonNode first = lines.get(0);
            String priceId = text(first.path("price"), "id");
            if (priceId != null) {
                return priceId;
            }
            return text(first.path("pricing").path("price_details"), "price");
        }
        return null;
    }

    private static String extractId(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        if (node.isString()) {
            String value = node.asString();
            return value == null || value.isBlank() ? null : value.strip();
        }
        if (node.isObject()) {
            return text(node, "id");
        }
        return null;
    }

    private static String text(JsonNode node, String field) {
        if (node == null || node.isMissingNode() || !node.has(field)) {
            return null;
        }
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || !value.isString()) {
            return null;
        }
        String str = value.asString();
        return str == null || str.isBlank() ? null : str.strip();
    }

    private static Instant epochSeconds(JsonNode node, String field) {
        if (node == null || node.isMissingNode() || !node.has(field)) {
            return null;
        }
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || !value.isNumber()) {
            return null;
        }
        long epoch = value.asLong();
        return epoch > 0 ? Instant.ofEpochSecond(epoch) : null;
    }

    private static Long parseLong(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value.strip());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
