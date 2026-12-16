package com.giftshop.backend.checkout;

/**
 * What the checkout needs from a payment provider. The domain depends on this
 * interface, not on Stripe: tests replace it with a mock, and changing provider
 * would only touch its implementation.
 */
public interface PaymentGateway {

    /**
     * Opens a payment page for this checkout.
     *
     * Idempotent: calling it again for the same checkout returns the same session,
     * even if the first call succeeded but its response was lost.
     *
     * @throws PaymentProviderException if the provider cannot be reached or refuses
     */
    PaymentSession createPaymentSession(Checkout checkout, String productName);
}
