package com.giftshop.backend.checkout;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.giftshop.backend.notification.EmailOutbox;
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
 *
 * <p>The confirmation email is recorded in the outbox inside the same
 * transaction, then sent and retried by the outbox dispatcher: never lost,
 * never announced for a gift card that was rolled back.
 */
@Service
public class CheckoutFulfillmentService {

    private static final Logger log = LoggerFactory.getLogger(CheckoutFulfillmentService.class);

    static final int MAX_ATTEMPTS = 5;

    private final CheckoutRepository checkoutRepository;
    private final OrderService orderService;
    private final TransactionTemplate transactionTemplate;
    private final EmailOutbox emailOutbox;

    public CheckoutFulfillmentService(CheckoutRepository checkoutRepository,
                                      OrderService orderService,
                                      TransactionTemplate transactionTemplate,
                                      EmailOutbox emailOutbox) {
        this.checkoutRepository = checkoutRepository;
        this.orderService = orderService;
        this.transactionTemplate = transactionTemplate;
        this.emailOutbox = emailOutbox;
    }

    public void onPaymentSucceeded(PaidCheckout paid) {
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            Optional<Order> created;
            try {
                created = transactionTemplate.execute(status -> fulfillInTransaction(paid));
            } catch (DataIntegrityViolationException e) {
                // Most likely a gift code collision: the whole attempt was rolled back
                log.warn("Fulfillment of checkout {} failed on attempt {}: retrying", paid.checkoutId(), attempt);
                continue;
            }
            // Committed: the gift card and its confirmation email exist together
            created.ifPresent(order -> log.debug("Checkout {} committed", paid.checkoutId()));
            return;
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

    /** @return the gift card created by this call, or empty if nothing was created */
    private Optional<Order> fulfillInTransaction(PaidCheckout paid) {
        Optional<Checkout> found = checkoutRepository.findByIdForUpdate(paid.checkoutId());
        if (found.isEmpty()) {
            log.error("Paid Stripe session {} refers to unknown checkout {}: manual review needed",
                paid.sessionId(), paid.checkoutId());
            return Optional.empty();
        }
        Checkout checkout = found.get();

        if (checkout.status() == CheckoutStatus.COMPLETED) {
            log.info("Checkout {} already fulfilled: duplicate event ignored", checkout.id());
            return Optional.empty();
        }
        if (checkout.status() != CheckoutStatus.PENDING) {
            log.error("Payment received for checkout {} in status {}: manual review needed (refund)",
                checkout.id(), checkout.status());
            return Optional.empty();
        }
        if (checkout.stripeSessionId() != null && !checkout.stripeSessionId().equals(paid.sessionId())) {
            log.error("Checkout {} is linked to another Stripe session than the paid one: manual review needed",
                checkout.id());
            return Optional.empty();
        }
        if (!isPaidInFull(checkout, paid)) {
            log.error("Amount paid for checkout {} does not match its price: manual review needed", checkout.id());
            return Optional.empty();
        }

        Order order = orderService.createForPaidCheckout(checkout.userId(), checkout.giftCardId(), checkout.amount());
        checkoutRepository.markCompleted(checkout.id(), order.id(), Instant.now());
        // Same transaction: the confirmation is recorded with the gift card, or not at all
        emailOutbox.purchaseConfirmation(order);
        // The order id only: never the gift code, which is a bearer secret
        log.info("Checkout {} fulfilled: order {} created", checkout.id(), order.id());
        return Optional.of(order);
    }

    private static boolean isPaidInFull(Checkout checkout, PaidCheckout paid) {
        return checkout.amount().movePointRight(2).longValueExact() == paid.amountMinor()
            && checkout.currency().equalsIgnoreCase(paid.currency());
    }
}
