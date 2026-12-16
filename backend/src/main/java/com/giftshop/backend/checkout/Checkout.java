package com.giftshop.backend.checkout;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.giftshop.backend.giftcard.GiftCard;

/**
 * A payment attempt for one gift card.
 *
 * @param amount            the price shown to the buyer, frozen at creation
 * @param idempotencyKey    sent by the client: retries of the same purchase reuse this checkout
 * @param stripeSessionId   set once the Stripe Checkout Session is created
 * @param stripeCheckoutUrl the Stripe payment page the buyer is redirected to
 * @param orderId           the gift card created once the payment is confirmed
 */
public record Checkout(
    UUID id,
    UUID userId,
    Long giftCardId,
    BigDecimal amount,
    String currency,
    UUID idempotencyKey,
    CheckoutStatus status,
    String stripeSessionId,
    String stripeCheckoutUrl,
    UUID orderId,
    Instant createdAt,
    Instant completedAt
) {

    public static final String CURRENCY = "EUR";

    /** A new payment attempt, at the current price of the gift card. */
    public static Checkout newPending(UUID userId, GiftCard giftCard, UUID idempotencyKey, Instant now) {
        return new Checkout(
            UUID.randomUUID(), userId, giftCard.id(), giftCard.amount(), CURRENCY,
            idempotencyKey, CheckoutStatus.PENDING, null, null, null, now, null);
    }
}
