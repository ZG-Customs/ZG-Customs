package hr.fer.zgcustoms.subscriptions;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class WorkshopSubscriptionRepository {
    public record WorkshopInfo(long id, long managerId, String name, String status, String managerEmail) {}

    public record PlanPrice(Long id, BigDecimal amount, String currency, String stripePriceId) {}

    public record SubscriptionRecord(
            long id,
            long workshopId,
            Long subscriptionPriceId,
            String stripeCustomerId,
            String stripeSubscriptionId,
            String stripePriceId,
            SubscriptionStatus status,
            String stripeStatus,
            boolean cancelAtPeriodEnd,
            Instant currentPeriodEnd,
            Instant lastEventCreatedAt) {}

    private final JdbcClient db;

    public WorkshopSubscriptionRepository(JdbcClient db) {
        this.db = db;
    }

    public Optional<WorkshopInfo> findActiveWorkshopOwnedBy(long workshopId, long managerId, boolean lock) {
        String sql = """
                SELECT w.id, w.manager_id, w.name, w.status, u.email AS manager_email
                FROM workshops w
                JOIN users u ON u.id = w.manager_id
                WHERE w.id = ? AND w.manager_id = ? AND w.status = 'ACTIVE'
                """;
        return db.sql(lock ? sql + " FOR UPDATE OF w" : sql)
                .params(workshopId, managerId)
                .query(WorkshopInfo.class)
                .optional();
    }

    public boolean workshopExists(long workshopId) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM workshops WHERE id = ?)")
                .param(workshopId)
                .query(Boolean.class)
                .single();
    }

    public Optional<PlanPrice> findCurrentActivePlanPrice() {
        return db.sql("""
                SELECT id, amount, currency, stripe_price_id
                FROM subscription_prices
                WHERE active = TRUE AND effective_from <= now()
                ORDER BY effective_from DESC, id DESC
                LIMIT 1
                """).query(PlanPrice.class).optional();
    }

    public Optional<Long> findPlanPriceIdByStripePriceId(String stripePriceId) {
        if (stripePriceId == null || stripePriceId.isBlank()) {
            return Optional.empty();
        }
        return db.sql("SELECT id FROM subscription_prices WHERE stripe_price_id = ?")
                .param(stripePriceId)
                .query(Long.class)
                .optional();
    }

    public Optional<SubscriptionRecord> findByWorkshopId(long workshopId, boolean lock) {
        String sql = """
                SELECT id, workshop_id, subscription_price_id, stripe_customer_id, stripe_subscription_id,
                       stripe_price_id, status, stripe_status, cancel_at_period_end,
                       current_period_end, last_event_created_at
                FROM workshop_subscriptions
                WHERE workshop_id = ?
                """;
        return db.sql(lock ? sql + " FOR UPDATE" : sql)
                .param(workshopId)
                .query(SubscriptionRecord.class)
                .optional();
    }

    public Optional<Long> findWorkshopIdByStripeSubscriptionId(String stripeSubscriptionId) {
        if (stripeSubscriptionId == null || stripeSubscriptionId.isBlank()) {
            return Optional.empty();
        }
        return db.sql("SELECT workshop_id FROM workshop_subscriptions WHERE stripe_subscription_id = ?")
                .param(stripeSubscriptionId)
                .query(Long.class)
                .optional();
    }

    public Optional<Long> findWorkshopIdByStripeCustomerId(String stripeCustomerId) {
        if (stripeCustomerId == null || stripeCustomerId.isBlank()) {
            return Optional.empty();
        }
        return db.sql("SELECT workshop_id FROM workshop_subscriptions WHERE stripe_customer_id = ?")
                .param(stripeCustomerId)
                .query(Long.class)
                .optional();
    }

    public boolean hasActiveSubscription(long workshopId) {
        return db.sql("""
                SELECT EXISTS (
                    SELECT 1
                    FROM workshop_subscriptions ws
                    JOIN workshops w ON w.id = ws.workshop_id
                    WHERE ws.workshop_id = ?
                      AND w.status = 'ACTIVE'
                      AND ws.status = 'ACTIVE'
                )
                """).param(workshopId).query(Boolean.class).single();
    }

    public void upsertCustomer(long workshopId, String stripeCustomerId, Long subscriptionPriceId, String stripePriceId) {
        db.sql("""
                INSERT INTO workshop_subscriptions (
                    workshop_id, subscription_price_id, stripe_customer_id, stripe_price_id,
                    status, stripe_status, cancel_at_period_end, updated_at
                )
                VALUES (?, ?, ?, ?, 'INACTIVE', 'none', FALSE, now())
                ON CONFLICT (workshop_id) DO UPDATE SET
                    stripe_customer_id = COALESCE(workshop_subscriptions.stripe_customer_id, EXCLUDED.stripe_customer_id),
                    subscription_price_id = COALESCE(EXCLUDED.subscription_price_id, workshop_subscriptions.subscription_price_id),
                    stripe_price_id = COALESCE(EXCLUDED.stripe_price_id, workshop_subscriptions.stripe_price_id),
                    updated_at = now()
                """)
                .param(workshopId)
                .param(subscriptionPriceId)
                .param(stripeCustomerId)
                .param(stripePriceId)
                .update();
    }

    public void upsertLifecycleState(
            long workshopId,
            Long subscriptionPriceId,
            String stripeCustomerId,
            String stripeSubscriptionId,
            String stripePriceId,
            SubscriptionStatus status,
            String stripeStatus,
            Boolean cancelAtPeriodEnd,
            Instant currentPeriodEnd,
            Instant eventCreatedAt) {
        db.sql("""
                INSERT INTO workshop_subscriptions (
                    workshop_id, subscription_price_id, stripe_customer_id, stripe_subscription_id,
                    stripe_price_id, status, stripe_status, cancel_at_period_end,
                    current_period_end, last_event_created_at, updated_at
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, COALESCE(?, FALSE), ?, ?, now())
                ON CONFLICT (workshop_id) DO UPDATE SET
                    subscription_price_id = COALESCE(EXCLUDED.subscription_price_id, workshop_subscriptions.subscription_price_id),
                    stripe_customer_id = COALESCE(EXCLUDED.stripe_customer_id, workshop_subscriptions.stripe_customer_id),
                    stripe_subscription_id = COALESCE(EXCLUDED.stripe_subscription_id, workshop_subscriptions.stripe_subscription_id),
                    stripe_price_id = COALESCE(EXCLUDED.stripe_price_id, workshop_subscriptions.stripe_price_id),
                    status = EXCLUDED.status,
                    stripe_status = EXCLUDED.stripe_status,
                    cancel_at_period_end = COALESCE(?, workshop_subscriptions.cancel_at_period_end),
                    current_period_end = COALESCE(EXCLUDED.current_period_end, workshop_subscriptions.current_period_end),
                    last_event_created_at = GREATEST(
                        COALESCE(workshop_subscriptions.last_event_created_at, EXCLUDED.last_event_created_at),
                        COALESCE(EXCLUDED.last_event_created_at, workshop_subscriptions.last_event_created_at)
                    ),
                    updated_at = now()
                """)
                .param(workshopId)
                .param(subscriptionPriceId)
                .param(stripeCustomerId)
                .param(stripeSubscriptionId)
                .param(stripePriceId)
                .param(status.name())
                .param(stripeStatus)
                .param(cancelAtPeriodEnd)
                .param(toTimestamp(currentPeriodEnd))
                .param(toTimestamp(eventCreatedAt))
                .param(cancelAtPeriodEnd)
                .update();
    }

    public boolean recordWebhookEventIfNew(
            String stripeEventId, String eventType, Long workshopId, Instant stripeCreatedAt) {
        int inserted = db.sql("""
                INSERT INTO stripe_webhook_events (stripe_event_id, event_type, workshop_id, stripe_created_at)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (stripe_event_id) DO NOTHING
                """)
                .param(stripeEventId)
                .param(eventType)
                .param(workshopId)
                .param(toTimestamp(stripeCreatedAt))
                .update();
        return inserted == 1;
    }

    private static Timestamp toTimestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }
}
