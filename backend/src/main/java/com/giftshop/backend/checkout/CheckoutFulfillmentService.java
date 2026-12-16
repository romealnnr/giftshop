package com.giftshop.backend.checkout;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.giftshop.backend.order.Order;
import com.giftshop.backend.order.OrderService;

/**
 * Turns a confirmed payment into a gift card, exactly once.
 *
 * <p>Stripe may deliver the same event several times, even concurrently. The
 * checkout row is locked (SELECT ... FOR UPDATE) and only a PENDING checkout is
 * fulfilled: a duplicate event finds it COMPLETED and does nothing.
 *
 * <p>One transaction per attempt, with the retry loop outside (see
 * {@link OrderService#create}): the gift card and the checkout completion are
 * committed together, or not at all, and a gift code collision rolls back the
 * whole attempt before retrying in a fresh transaction.
 */
@Service
public class CheckoutFulfillmentService {

    private static final Logger log = LoggerFactory.getLogger(CheckoutFulfillmentService.class);

    static final int MAX_ATTEMPTS = 5;

    private final CheckoutRepository checkoutRepository;
    private final OrderService orderService;
    private final TransactionTemplate transactionTemplate;

    public CheckoutFulfillmentService(CheckoutRepository checkoutRepository,
                                      OrderService orderService,
                                      TransactionTemplate transactionTemplate) {
        this.checkoutRepository = checkoutRepository;
        this.orderService = orderService;
        this.transactionTemplate = transactionTemplate;
    }

    public void onPaymentSucceeded(PaidCheckout paid) {
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                transactionTemplate.executeWithoutResult(status -> fulfillInTransaction(paid));
                return;
            } catch (DataIntegrityViolationException e) {
                // Most likely a gift code collision: the whole attempt was rolled back
                log.warn("Fulfillment of checkout {} failed on attempt {}: retrying", paid.checkoutId(), attempt);
            }
        }
        // Not caught by the webhook: Stripe gets an error and delivers the event again later
        throw new IllegalStateException("Could not fulfill checkout " + paid.checkoutId()
            + " after " + MAX_ATTEMPTS + " attempts");
    }

    /** A Stripe session expired without payment: its checkout can never be paid. */
    public void onSessionExpired(UUID checkoutId) {
        if (checkoutRepository.markExpired(checkoutId)) {
            log.info("Checkout {} expired without payment", checkoutId);
        }
    }

    private void fulfillInTransaction(PaidCheckout paid) {
        Optional<Checkout> found = checkoutRepository.findByIdForUpdate(paid.checkoutId());
        if (found.isEmpty()) {
            log.error("Paid Stripe session {} refers to unknown checkout {}: manual review needed",
                paid.sessionId(), paid.checkoutId());
            return;
        }
        Checkout checkout = found.get();

        if (checkout.status() == CheckoutStatus.COMPLETED) {
            log.info("Checkout {} already fulfilled: duplicate event ignored", checkout.id());
            return;
        }
        if (checkout.status() != CheckoutStatus.PENDING) {
            log.error("Payment received for checkout {} in status {}: manual review needed (refund)",
                checkout.id(), checkout.status());
            return;
        }
        if (checkout.stripeSessionId() != null && !checkout.stripeSessionId().equals(paid.sessionId())) {
            log.error("Checkout {} is linked to another Stripe session than the paid one: manual review needed",
                checkout.id());
            return;
        }
        if (!isPaidInFull(checkout, paid)) {
            log.error("Amount paid for checkout {} does not match its price: manual review needed", checkout.id());
            return;
        }

        Order order = orderService.createForPaidCheckout(checkout.userId(), checkout.giftCardId(), checkout.amount());
        checkoutRepository.markCompleted(checkout.id(), order.id(), Instant.now());
        // The order id only: never the gift code, which is a bearer secret
        log.info("Checkout {} fulfilled: order {} created", checkout.id(), order.id());
    }

    private static boolean isPaidInFull(Checkout checkout, PaidCheckout paid) {
        return checkout.amount().movePointRight(2).longValueExact() == paid.amountMinor()
            && checkout.currency().equalsIgnoreCase(paid.currency());
    }
}
