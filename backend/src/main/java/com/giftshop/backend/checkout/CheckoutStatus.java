package com.giftshop.backend.checkout;

public enum CheckoutStatus {
    /** Created, waiting for the buyer to pay on the Stripe page. */
    PENDING,
    /** Payment confirmed by Stripe: the gift card has been created. */
    COMPLETED,
    /** The Stripe session expired without payment. */
    EXPIRED
}
