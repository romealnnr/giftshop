package com.giftshop.backend.checkout;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface CheckoutJpaRepository extends JpaRepository<CheckoutEntity, UUID> {

    Optional<CheckoutEntity> findByUserIdAndIdempotencyKey(UUID userId, UUID idempotencyKey);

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
}
