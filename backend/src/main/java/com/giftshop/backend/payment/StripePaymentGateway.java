package com.giftshop.backend.payment;

import java.math.BigDecimal;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.giftshop.backend.checkout.Checkout;
import com.giftshop.backend.checkout.CheckoutProperties;
import com.giftshop.backend.checkout.PaymentGateway;
import com.giftshop.backend.checkout.PaymentProviderException;
import com.giftshop.backend.checkout.PaymentSession;
import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.param.checkout.SessionCreateParams;

@Component
public class StripePaymentGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(StripePaymentGateway.class);

    private final StripeClient stripeClient;
    private final CheckoutProperties properties;

    public StripePaymentGateway(StripeClient stripeClient, CheckoutProperties properties) {
        this.stripeClient = stripeClient;
        this.properties = properties;
    }

    @Override
    public PaymentSession createPaymentSession(Checkout checkout, String productName) {
        // Same checkout => same Stripe idempotency key => Stripe returns the same session
        RequestOptions options = RequestOptions.builder()
            .setIdempotencyKey("checkout-" + checkout.id())
            .build();
        try {
            Session session = stripeClient.v1().checkout().sessions()
                .create(buildParams(checkout, productName), options);
            return new PaymentSession(session.getId(), session.getUrl());
        } catch (StripeException e) {
            // Stripe's request id lets Stripe support find this exact call
            log.error("Stripe refused to create a Checkout Session for checkout {} (request id {}): {}",
                checkout.id(), e.getRequestId(), e.getMessage());
            throw new PaymentProviderException(e);
        }
    }

    /**
     * Built only from the stored checkout: every parameter is the same when the
     * call is retried, which Stripe requires to reuse an idempotency key.
     */
    SessionCreateParams buildParams(Checkout checkout, String productName) {
        String publicUrl = properties.publicUrl();
        return SessionCreateParams.builder()
            .setMode(SessionCreateParams.Mode.PAYMENT)
            // Links the Stripe session back to our checkout, for the webhook
            .setClientReferenceId(checkout.id().toString())
            .putMetadata("checkout_id", checkout.id().toString())
            // Our checkout id: the success page polls its status (owner only)
            .setSuccessUrl(publicUrl + "/checkout/success?checkout_id=" + checkout.id())
            .setCancelUrl(publicUrl + "/checkout/cancel")
            // From the creation time, not "now": identical on every retry
            .setExpiresAt(checkout.createdAt().plus(properties.sessionTtl()).getEpochSecond())
            .addLineItem(SessionCreateParams.LineItem.builder()
                .setQuantity(1L)
                .setPriceData(SessionCreateParams.LineItem.PriceData.builder()
                    .setCurrency(checkout.currency().toLowerCase(Locale.ROOT))
                    .setUnitAmount(toMinorUnits(checkout.amount()))
                    .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
                        .setName(productName)
                        .build())
                    .build())
                .build())
            .build();
    }

    /** 25.00 EUR -> 2500 cents. Exact: throws instead of rounding a fraction of a cent. */
    static long toMinorUnits(BigDecimal amount) {
        return amount.movePointRight(2).longValueExact();
    }
}
