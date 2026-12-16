package com.giftshop.backend.checkout;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "checkouts")
class CheckoutEntity {

    @Id
    private UUID id;

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "gift_card_id", nullable = false)
    private Long giftCardId;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "idempotency_key", nullable = false)
    private UUID idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CheckoutStatus status;

    @Column(name = "stripe_session_id")
    private String stripeSessionId;

    @Column(name = "stripe_checkout_url", length = 2048)
    private String stripeCheckoutUrl;

    @Column(name = "order_id")
    private UUID orderId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected CheckoutEntity() {
        // required by JPA
    }

    static CheckoutEntity from(Checkout checkout) {
        CheckoutEntity entity = new CheckoutEntity();
        entity.id = checkout.id();
        entity.userId = checkout.userId();
        entity.giftCardId = checkout.giftCardId();
        entity.amount = checkout.amount();
        entity.currency = checkout.currency();
        entity.idempotencyKey = checkout.idempotencyKey();
        entity.status = checkout.status();
        entity.stripeSessionId = checkout.stripeSessionId();
        entity.stripeCheckoutUrl = checkout.stripeCheckoutUrl();
        entity.orderId = checkout.orderId();
        entity.createdAt = checkout.createdAt();
        entity.completedAt = checkout.completedAt();
        return entity;
    }

    Checkout toCheckout() {
        return new Checkout(id, userId, giftCardId, amount, currency, idempotencyKey, status,
            stripeSessionId, stripeCheckoutUrl, orderId, createdAt, completedAt);
    }
}
