package hr.fer.zgcustoms.subscriptions;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import hr.fer.zgcustoms.accounts.Accounts;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class WorkshopSubscriptionService {
    public record PlanView(BigDecimal amount, String currency, String interval, String stripePriceId) {}

    public record SubscriptionView(
            long workshopId,
            SubscriptionStatus status,
            String stripeStatus,
            boolean entitled,
            boolean cancelAtPeriodEnd,
            Instant currentPeriodEnd,
            boolean hasBillingAccount,
            boolean billingEnabled,
            PlanView plan) {}

    public record SessionUrlResponse(String sessionId, String url) {}

    private final Accounts accounts;
    private final WorkshopSubscriptionRepository repository;
    private final StripeGateway stripeGateway;
    private final StripeProperties properties;

    public WorkshopSubscriptionService(
            Accounts accounts,
            WorkshopSubscriptionRepository repository,
            StripeGateway stripeGateway,
            StripeProperties properties) {
        this.accounts = accounts;
        this.repository = repository;
        this.stripeGateway = stripeGateway;
        this.properties = properties;
    }

    public SubscriptionView getSubscription(OidcUser identity, long workshopId) {
        requireWorkshopManager(identity, workshopId, false);
        var plan = resolvePlan();
        var record = repository.findByWorkshopId(workshopId, false).orElse(null);

        SubscriptionStatus status = record == null ? SubscriptionStatus.INACTIVE : record.status();
        String stripeStatus = record == null ? "none" : record.stripeStatus();
        boolean cancelAtPeriodEnd = record != null && record.cancelAtPeriodEnd();
        Instant currentPeriodEnd = record == null ? null : record.currentPeriodEnd();
        boolean hasBillingAccount = record != null
                && record.stripeCustomerId() != null
                && !record.stripeCustomerId().isBlank();

        return new SubscriptionView(
                workshopId,
                status,
                stripeStatus,
                status == SubscriptionStatus.ACTIVE,
                cancelAtPeriodEnd,
                currentPeriodEnd,
                hasBillingAccount,
                properties.isEnabled(),
                new PlanView(plan.amount(), plan.currency(), "month", plan.stripePriceId()));
    }

    @Transactional
    public SessionUrlResponse createCheckoutSession(OidcUser identity, long workshopId) {
        var workshop = requireWorkshopManager(identity, workshopId, true);
        var plan = resolvePlan();
        if (!properties.isEnabled() || !hasText(properties.getSecretKey()) || !hasText(plan.stripePriceId())) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Stripe billing is not configured");
        }

        var existing = repository.findByWorkshopId(workshopId, true).orElse(null);
        if (existing != null && existing.status() == SubscriptionStatus.ACTIVE) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Workshop already has an active subscription");
        }

        String customerId = existing == null ? null : existing.stripeCustomerId();
        if (!hasText(customerId)) {
            try {
                customerId = stripeGateway.createCustomer(
                        workshop.id(),
                        workshop.name(),
                        workshop.managerEmail(),
                        "workshop-customer-" + workshop.id());
            } catch (StripeApiException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to create Stripe customer");
            }
            repository.upsertCustomer(workshop.id(), customerId, plan.id(), plan.stripePriceId());
        }

        String successUrl = properties.resolvePublicUrl(properties.getCheckoutSuccessPath());
        String cancelUrl = properties.resolvePublicUrl(properties.getCheckoutCancelPath());

        try {
            var session = stripeGateway.createCheckoutSession(new StripeGateway.CheckoutSessionRequest(
                    workshop.id(),
                    customerId,
                    plan.stripePriceId(),
                    successUrl,
                    cancelUrl,
                    "workshop-checkout-" + workshop.id() + "-" + UUID.randomUUID()));
            return new SessionUrlResponse(session.sessionId(), session.url());
        } catch (StripeApiException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to create Stripe checkout session");
        }
    }

    @Transactional
    public SessionUrlResponse createPortalSession(OidcUser identity, long workshopId) {
        requireWorkshopManager(identity, workshopId, true);
        if (!properties.isPortalConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Stripe billing is not configured");
        }

        var existing = repository.findByWorkshopId(workshopId, true).orElse(null);
        if (existing == null || !hasText(existing.stripeCustomerId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Workshop has no Stripe billing account yet");
        }

        String returnUrl = properties.resolvePublicUrl(properties.getPortalReturnPath());
        try {
            var session = stripeGateway.createBillingPortalSession(
                    existing.stripeCustomerId(),
                    returnUrl,
                    "workshop-portal-" + workshopId + "-" + UUID.randomUUID());
            return new SessionUrlResponse(session.sessionId(), session.url());
        } catch (StripeApiException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to create Stripe billing portal session");
        }
    }

    private WorkshopSubscriptionRepository.WorkshopInfo requireWorkshopManager(
            OidcUser identity, long workshopId, boolean lock) {
        var account = accounts.current(identity, lock);
        account.requireActive(Accounts.Role.MANAGER);
        return repository.findActiveWorkshopOwnedBy(workshopId, account.id(), lock)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }

    private WorkshopSubscriptionRepository.PlanPrice resolvePlan() {
        return repository.findCurrentActivePlanPrice()
                .orElseGet(() -> new WorkshopSubscriptionRepository.PlanPrice(
                        null,
                        properties.getPlanAmount(),
                        properties.getPlanCurrency(),
                        hasText(properties.getPriceId()) ? properties.getPriceId().strip() : null));
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
