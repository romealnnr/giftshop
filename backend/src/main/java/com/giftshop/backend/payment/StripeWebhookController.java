package com.giftshop.backend.payment;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Event;
import com.stripe.net.Webhook;

/**
 * Receives Stripe events. Public (Stripe has no JWT): every request is
 * authenticated by its Stripe-Signature header instead.
 */
@RestController
@RequestMapping("/api/stripe/webhook")
public class StripeWebhookController {

    private static final Logger log = LoggerFactory.getLogger(StripeWebhookController.class);

    private final StripeProperties properties;
    private final StripeWebhookHandler handler;

    public StripeWebhookController(StripeProperties properties, StripeWebhookHandler handler) {
        this.properties = properties;
        this.handler = handler;
    }

    /**
     * The body is taken as a raw String: the signature is computed by Stripe on
     * the exact bytes it sent. Parsing the JSON into an object first and
     * serializing it again could change a single space and break the check.
     *
     * <p>constructEvent checks the HMAC-SHA256 signature with the webhook secret,
     * and the signed timestamp: an event older than 5 minutes is refused (replay).
     */
    @PostMapping
    public ResponseEntity<Void> receive(@RequestBody String payload,
                                        @RequestHeader("Stripe-Signature") String signature) {
        Event event;
        try {
            event = Webhook.constructEvent(payload, signature, properties.webhookSecret());
        } catch (SignatureVerificationException e) {
            log.warn("Stripe webhook rejected: invalid or expired signature");
            return ResponseEntity.badRequest().build();
        }
        log.info("Stripe event {} received: {}", event.getId(), event.getType());
        handler.handle(event);
        return ResponseEntity.ok().build();
    }
}
