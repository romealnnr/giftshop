package com.giftshop.backend.checkout;

import java.util.UUID;

/**
 * What the success page needs: no amount, no Stripe ids, no URL.
 *
 * @param orderId the gift card, once the payment is confirmed; null before
 */
public record CheckoutStatusResponse(UUID checkoutId, CheckoutStatus status, UUID orderId) {

    static CheckoutStatusResponse from(Checkout checkout) {
        return new CheckoutStatusResponse(checkout.id(), checkout.status(), checkout.orderId());
    }
}
