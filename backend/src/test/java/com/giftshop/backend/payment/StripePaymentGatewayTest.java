package com.giftshop.backend.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.giftshop.backend.checkout.Checkout;
import com.giftshop.backend.checkout.CheckoutProperties;
import com.giftshop.backend.giftcard.GiftCard;
import com.stripe.StripeClient;
import com.stripe.param.checkout.SessionCreateParams;

class StripePaymentGatewayTest {

    private final StripePaymentGateway gateway = new StripePaymentGateway(
        mock(StripeClient.class), new CheckoutProperties("https://shop.example", Duration.ofHours(1)));

    private final Checkout checkout = Checkout.newPending(
        UUID.randomUUID(),
        new GiftCard(1L, "Carte Cinéma", "Loisirs", new BigDecimal("25.00")),
        UUID.randomUUID(),
        Instant.parse("2026-12-16T10:00:00Z"));

    @Test
    void sendsThePriceFromTheCheckout_inCents() {
        SessionCreateParams params = gateway.buildParams(checkout, "Carte Cinéma");

        SessionCreateParams.LineItem item = params.getLineItems().get(0);
        assertThat(item.getQuantity()).isEqualTo(1L);
        assertThat(item.getPriceData().getUnitAmount()).isEqualTo(2500L);
        assertThat(item.getPriceData().getCurrency()).isEqualTo("eur");
        assertThat(item.getPriceData().getProductData().getName()).isEqualTo("Carte Cinéma");
    }

    @Test
    void linksTheStripeSessionToTheCheckout() {
        SessionCreateParams params = gateway.buildParams(checkout, "Carte Cinéma");

        assertThat(params.getMode()).isEqualTo(SessionCreateParams.Mode.PAYMENT);
        assertThat(params.getClientReferenceId()).isEqualTo(checkout.id().toString());
        assertThat(params.getMetadata()).containsEntry("checkout_id", checkout.id().toString());
    }

    @Test
    void returnUrlsComeFromConfiguration_notFromTheRequest() {
        SessionCreateParams params = gateway.buildParams(checkout, "Carte Cinéma");

        assertThat(params.getSuccessUrl())
            .isEqualTo("https://shop.example/checkout/success?session_id={CHECKOUT_SESSION_ID}");
        assertThat(params.getCancelUrl()).isEqualTo("https://shop.example/checkout/cancel");
    }

    @Test
    void expiryIsComputedFromCreation_soRetriesSendIdenticalParameters() {
        long first = gateway.buildParams(checkout, "Carte Cinéma").getExpiresAt();
        long retry = gateway.buildParams(checkout, "Carte Cinéma").getExpiresAt();

        assertThat(first).isEqualTo(retry)
            .isEqualTo(Instant.parse("2026-12-16T11:00:00Z").getEpochSecond());
    }

    @Test
    void toMinorUnits_neverRoundsSilently() {
        assertThat(StripePaymentGateway.toMinorUnits(new BigDecimal("25.00"))).isEqualTo(2500L);
        assertThat(StripePaymentGateway.toMinorUnits(new BigDecimal("0.01"))).isEqualTo(1L);
        assertThatThrownBy(() -> StripePaymentGateway.toMinorUnits(new BigDecimal("1.005")))
            .isInstanceOf(ArithmeticException.class);
    }
}
