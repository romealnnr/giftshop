package com.giftshop.backend.payment;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.giftshop.backend.checkout.CheckoutFulfillmentService;
import com.giftshop.backend.checkout.PaidCheckout;
import com.stripe.model.Event;
import com.stripe.net.ApiResource;

class StripeWebhookHandlerTest {

    private final CheckoutFulfillmentService fulfillment = mock(CheckoutFulfillmentService.class);
    private final StripeWebhookHandler handler = new StripeWebhookHandler(fulfillment);
    private final UUID checkoutId = UUID.randomUUID();

    @Test
    void paidSession_isFulfilled() {
        handler.handle(event("checkout.session.completed", "paid", checkoutId.toString()));

        verify(fulfillment).onPaymentSucceeded(new PaidCheckout(checkoutId, "cs_test_1", 2500L, "eur"));
    }

    @Test
    void delayedPaymentSuccess_isFulfilled() {
        handler.handle(event("checkout.session.async_payment_succeeded", "paid", checkoutId.toString()));

        verify(fulfillment).onPaymentSucceeded(new PaidCheckout(checkoutId, "cs_test_1", 2500L, "eur"));
    }

    @Test
    void completedButUnpaidSession_isNotFulfilled() {
        handler.handle(event("checkout.session.completed", "unpaid", checkoutId.toString()));

        verifyNoInteractions(fulfillment);
    }

    @Test
    void sessionWithoutOurReference_isIgnored() {
        handler.handle(event("checkout.session.completed", "paid", null));

        verifyNoInteractions(fulfillment);
    }

    @Test
    void expiredSession_expiresTheCheckout() {
        handler.handle(event("checkout.session.expired", "unpaid", checkoutId.toString()));

        verify(fulfillment).onSessionExpired(checkoutId);
    }

    @Test
    void otherEvents_areIgnored() {
        handler.handle(event("customer.created", "paid", checkoutId.toString()));

        verifyNoInteractions(fulfillment);
    }

    private static Event event(String type, String paymentStatus, String clientReferenceId) {
        String reference = clientReferenceId == null ? "null" : "\"" + clientReferenceId + "\"";
        String json = """
            {"id": "evt_test_1", "object": "event", "type": "%s",
             "data": {"object": {
               "id": "cs_test_1", "object": "checkout.session",
               "payment_status": "%s", "client_reference_id": %s,
               "amount_total": 2500, "currency": "eur",
               "customer_details": {"email": "buyer@example.com", "name": "Test Buyer"}}}}
            """.formatted(type, paymentStatus, reference);
        return ApiResource.GSON.fromJson(json, Event.class);
    }
}
