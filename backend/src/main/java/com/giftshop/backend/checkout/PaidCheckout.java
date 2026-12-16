package com.giftshop.backend.checkout;

import java.util.UUID;

/**
 * What the payment provider reports about a paid checkout. Only what fulfillment
 * needs: the buyer's name and email address sent by Stripe are never stored.
 *
 * @param amountMinor the amount paid, in cents
 */
public record PaidCheckout(UUID checkoutId, String sessionId, long amountMinor, String currency) {
}
