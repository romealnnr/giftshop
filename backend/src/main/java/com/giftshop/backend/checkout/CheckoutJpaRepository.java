package com.giftshop.backend.checkout;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

interface CheckoutJpaRepository extends JpaRepository<CheckoutEntity, UUID> {

    Optional<CheckoutEntity> findByUserIdAndIdempotencyKey(UUID userId, UUID idempotencyKey);

    Optional<CheckoutEntity> findByIdAndUserId(UUID id, UUID userId);

    /**
     * SELECT ... FOR UPDATE: a second transaction asking for the same checkout
     * waits until the first one commits, then sees its result.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CheckoutEntity c where c.id = :id")
    Optional<CheckoutEntity> findByIdForUpdate(@Param("id") UUID id);

    /** Only attaches a session to a checkout that has none yet: never overwrites. */
    @Modifying
    @Query("""
        update CheckoutEntity c
           set c.stripeSessionId = :sessionId, c.stripeCheckoutUrl = :checkoutUrl
         where c.id = :id and c.stripeSessionId is null
        """)
    int attachStripeSession(@Param("id") UUID id,
                            @Param("sessionId") String sessionId,
                            @Param("checkoutUrl") String checkoutUrl);

    /** PENDING -> COMPLETED only: a checkout is never completed twice. */
    @Modifying
    @Query("""
        update CheckoutEntity c
           set c.status = :completed, c.orderId = :orderId, c.completedAt = :completedAt
         where c.id = :id and c.status = :pending
        """)
    int markCompleted(@Param("id") UUID id,
                      @Param("orderId") UUID orderId,
                      @Param("completedAt") Instant completedAt,
                      @Param("pending") CheckoutStatus pending,
                      @Param("completed") CheckoutStatus completed);

    /** PENDING -> EXPIRED only: a paid checkout never becomes expired. */
    @Modifying
    @Query("update CheckoutEntity c set c.status = :expired where c.id = :id and c.status = :pending")
    int markExpired(@Param("id") UUID id,
                    @Param("pending") CheckoutStatus pending,
                    @Param("expired") CheckoutStatus expired);
}
