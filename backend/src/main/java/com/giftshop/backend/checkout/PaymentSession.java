package com.giftshop.backend.checkout;

/**
 * A payment page opened by the payment provider.
 *
 * @param id  the provider's session identifier
 * @param url the page the buyer is redirected to
 */
public record PaymentSession(String id, String url) {
}
