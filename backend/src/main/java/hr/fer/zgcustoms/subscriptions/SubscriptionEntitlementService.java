package hr.fer.zgcustoms.subscriptions;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SubscriptionEntitlementService {
    private final WorkshopSubscriptionRepository repository;

    public SubscriptionEntitlementService(WorkshopSubscriptionRepository repository) {
        this.repository = repository;
    }

    public boolean hasActiveSubscription(long workshopId) {
        return repository.hasActiveSubscription(workshopId);
    }

    public void requireActiveSubscription(long workshopId) {
        if (!hasActiveSubscription(workshopId)) {
            throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED, "Active workshop subscription is required");
        }
    }
}
