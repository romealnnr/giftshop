package com.giftshop.backend.notification;

import java.math.BigDecimal;
import java.util.UUID;

/** An email waiting in the outbox. No address: it is read when sending. */
public record OutboxEmail(
    UUID id,
    String type,
    UUID orderId,
    UUID userId,
    String giftCardName,
    BigDecimal amount,
    int attempts
) {

    public static final String PURCHASE_CONFIRMATION = "PURCHASE_CONFIRMATION";
}
