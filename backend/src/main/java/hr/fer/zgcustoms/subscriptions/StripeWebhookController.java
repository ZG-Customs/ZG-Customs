package hr.fer.zgcustoms.subscriptions;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/webhooks/stripe")
public class StripeWebhookController {
    private final StripeWebhookService webhookService;

    public StripeWebhookController(StripeWebhookService webhookService) {
        this.webhookService = webhookService;
    }

    @PostMapping
    public StripeWebhookService.WebhookResponse receive(
            @RequestBody(required = false) byte[] rawPayload,
            @RequestHeader(name = "Stripe-Signature", required = false) String signatureHeader) {
        return webhookService.handleWebhook(rawPayload, signatureHeader);
    }
}
