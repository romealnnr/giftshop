package com.giftshop.backend.checkout;

import java.util.Optional;
import java.util.UUID;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class CheckoutRepository {

    static final String IDEMPOTENCY_KEY_CONSTRAINT = "uq_checkouts_user_idempotency_key";

    private final CheckoutJpaRepository jpaRepository;

    public CheckoutRepository(CheckoutJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    /**
     * Saves a new checkout, unless this user already used this idempotency key.
     *
     * The UNIQUE (user_id, idempotency_key) constraint decides, even when two
     * requests with the same key arrive at the same time: checking first in Java
     * ("does it exist?") and inserting afterwards would let both requests through.
     *
     * @return false if the idempotency key was already used by this user
     */
    public boolean saveIfIdempotencyKeyIsNew(Checkout checkout) {
        try {
            jpaRepository.saveAndFlush(CheckoutEntity.from(checkout));
            return true;
        } catch (DataIntegrityViolationException e) {
            if (isViolationOf(e, IDEMPOTENCY_KEY_CONSTRAINT)) {
                return false;
            }
            // Any other violation (unknown gift card, invalid amount...) is a real error
            throw e;
        }
    }

    public Optional<Checkout> findByUserIdAndIdempotencyKey(UUID userId, UUID idempotencyKey) {
        return jpaRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey)
            .map(CheckoutEntity::toCheckout);
    }

    /**
     * Records the Stripe session of a checkout.
     *
     * @return false if the checkout already has a session (it is never overwritten)
     */
    @Transactional
    public boolean attachStripeSession(UUID checkoutId, String sessionId, String checkoutUrl) {
        return jpaRepository.attachStripeSession(checkoutId, sessionId, checkoutUrl) == 1;
    }

    private static boolean isViolationOf(DataIntegrityViolationException e, String constraintName) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) {
                return constraintName.equalsIgnoreCase(violation.getConstraintName());
            }
        }
        return false;
    }
}
