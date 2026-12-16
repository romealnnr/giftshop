package com.giftshop.backend.checkout;

import java.util.UUID;

/**
 * @param checkoutUrl the Stripe payment page the frontend redirects the buyer to
 */
public record CheckoutStarted(UUID checkoutId, String checkoutUrl) {
}
