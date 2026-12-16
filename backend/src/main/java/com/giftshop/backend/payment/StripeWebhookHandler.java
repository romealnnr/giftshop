package com.giftshop.backend.payment;

import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.giftshop.backend.checkout.CheckoutFulfillmentService;
import com.giftshop.backend.checkout.PaidCheckout;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.stripe.model.Event;

/**
 * Turns verified Stripe events into calls to the checkout domain.
 *
 * <p>Never logs the event content: it contains the buyer's name and email
 * address (personal data). Only the event id and type are logged.
 */
@Component
public class StripeWebhookHandler {

    private static final Logger log = LoggerFactory.getLogger(StripeWebhookHandler.class);

    private final CheckoutFulfillmentService fulfillmentService;

    public StripeWebhookHandler(CheckoutFulfillmentService fulfillmentService) {
        this.fulfillmentService = fulfillmentService;
    }

    public void handle(Event event) {
        switch (event.getType()) {
            // async_payment_succeeded: delayed payment methods (e.g. SEPA debit) succeed later
            case "checkout.session.completed", "checkout.session.async_payment_succeeded" -> onSessionPaid(event);
            case "checkout.session.expired" -> onSessionExpired(event);
            default -> log.debug("Stripe event {} of type {} ignored", event.getId(), event.getType());
        }
    }

    private void onSessionPaid(Event event) {
        JsonObject session = sessionOf(event);

        // A completed session is not always paid: delayed methods complete first, pay later
        if (!"paid".equals(text(session, "payment_status"))) {
            log.info("Stripe event {}: session completed but not paid yet", event.getId());
            return;
        }
        Optional<UUID> checkoutId = checkoutIdOf(session);
        if (checkoutId.isEmpty()) {
            log.warn("Stripe event {}: session without a checkout reference, ignored", event.getId());
            return;
        }
        fulfillmentService.onPaymentSucceeded(new PaidCheckout(
            checkoutId.get(),
            text(session, "id"),
            session.get("amount_total").getAsLong(),
            text(session, "currency")));
    }

    private void onSessionExpired(Event event) {
        checkoutIdOf(sessionOf(event)).ifPresent(fulfillmentService::onSessionExpired);
    }

    /**
     * The raw JSON of the session. The typed deserializer of stripe-java refuses
     * events sent with another API version than the one the library is built for;
     * the few fields read here are stable across versions.
     */
    private static JsonObject sessionOf(Event event) {
        return JsonParser.parseString(event.getDataObjectDeserializer().getRawJson()).getAsJsonObject();
    }

    private static Optional<UUID> checkoutIdOf(JsonObject session) {
        String reference = text(session, "client_reference_id");
        if (reference == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(reference));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static String text(JsonObject object, String field) {
        JsonElement value = object.get(field);
        return value == null || value.isJsonNull() ? null : value.getAsString();
    }
}
