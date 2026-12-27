package hr.fer.zgcustoms.subscriptions;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/workshops/{workshopId}/subscription")
public class WorkshopSubscriptionController {
    private final WorkshopSubscriptionService service;

    public WorkshopSubscriptionController(WorkshopSubscriptionService service) {
        this.service = service;
    }

    @GetMapping
    public WorkshopSubscriptionService.SubscriptionView status(
            @AuthenticationPrincipal OidcUser identity, @PathVariable long workshopId) {
        return service.getSubscription(identity, workshopId);
    }

    @PostMapping("/checkout-session")
    @ResponseStatus(HttpStatus.CREATED)
    public WorkshopSubscriptionService.SessionUrlResponse createCheckoutSession(
            @AuthenticationPrincipal OidcUser identity, @PathVariable long workshopId) {
        return service.createCheckoutSession(identity, workshopId);
    }

    @PostMapping("/portal-session")
    @ResponseStatus(HttpStatus.CREATED)
    public WorkshopSubscriptionService.SessionUrlResponse createPortalSession(
            @AuthenticationPrincipal OidcUser identity, @PathVariable long workshopId) {
        return service.createPortalSession(identity, workshopId);
    }
}
