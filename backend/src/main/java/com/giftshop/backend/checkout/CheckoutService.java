package com.giftshop.backend.checkout;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.giftshop.backend.giftcard.GiftCard;
import com.giftshop.backend.giftcard.GiftCardService;
import com.giftshop.backend.user.UserService;

@Service
public class CheckoutService {

    private final CheckoutRepository repository;
    private final GiftCardService giftCardService;
    private final UserService userService;
    private final PaymentGateway paymentGateway;

    public CheckoutService(CheckoutRepository repository, GiftCardService giftCardService,
                           UserService userService, PaymentGateway paymentGateway) {
        this.repository = repository;
        this.giftCardService = giftCardService;
        this.userService = userService;
        this.paymentGateway = paymentGateway;
    }

    /**
     * Starts the purchase of a gift card: records a payment attempt, then opens
     * a Stripe payment page. The gift card itself is only created once Stripe
     * confirms the payment (webhook).
     *
     * Idempotent: the same Idempotency-Key always leads to the same payment page.
     *
     * Not @Transactional on purpose: the call to Stripe is a network call that can
     * take seconds. Inside a transaction, it would hold a database connection the
     * whole time, and under load the connection pool would run out.
     */
    public CheckoutStarted start(UUID userId, Long giftCardId, UUID idempotencyKey) {
        userService.requireActiveUser(userId);

        Optional<Checkout> existing = repository.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
        if (existing.isPresent()) {
            return resume(existing.get(), giftCardId);
        }

        GiftCard giftCard = giftCardService.getById(giftCardId);
        Checkout checkout = Checkout.newPending(userId, giftCard, idempotencyKey, Instant.now());
        if (!repository.saveIfIdempotencyKeyIsNew(checkout)) {
            // A concurrent request with the same key was saved first: continue with it
            Checkout winner = repository.findByUserIdAndIdempotencyKey(userId, idempotencyKey).orElseThrow();
            return resume(winner, giftCardId);
        }
        return openPaymentSession(checkout, giftCard.name());
    }

    /** The status of one of the user's checkouts, polled by the success page. */
    public CheckoutStatusResponse getStatus(UUID checkoutId, UUID userId) {
        return repository.findByIdForUser(checkoutId, userId)
            .map(CheckoutStatusResponse::from)
            .orElseThrow(CheckoutNotFoundException::new);
    }

    private CheckoutStarted resume(Checkout checkout, Long giftCardId) {
        if (!checkout.giftCardId().equals(giftCardId)) {
            throw new IdempotencyKeyReusedException();
        }
        if (checkout.status() != CheckoutStatus.PENDING) {
            throw new CheckoutNotPendingException();
        }
        if (checkout.stripeCheckoutUrl() != null) {
            return new CheckoutStarted(checkout.id(), checkout.stripeCheckoutUrl());
        }
        // Saved, but its payment page is missing (crash between the two steps, or a
        // concurrent request still running): the gateway is idempotent per checkout,
        // so this returns the same session if it was already created
        return openPaymentSession(checkout, giftCardService.getById(giftCardId).name());
    }

    private CheckoutStarted openPaymentSession(Checkout checkout, String productName) {
        PaymentSession session = paymentGateway.createPaymentSession(checkout, productName);
        repository.attachStripeSession(checkout.id(), session.id(), session.url());
        return new CheckoutStarted(checkout.id(), session.url());
    }
}
