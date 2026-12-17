package com.giftshop.backend.notification;

import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.giftshop.backend.order.Order;

@Service
public class EmailOutbox {

    private final EmailOutboxRepository repository;

    public EmailOutbox(EmailOutboxRepository repository) {
        this.repository = repository;
    }

    /**
     * Records the purchase confirmation of a gift card. MANDATORY: it must be part
     * of the transaction that creates the gift card, so that both exist, or neither.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void purchaseConfirmation(Order order) {
        if (order.userId() == null) {
            return;
        }
        repository.enqueue(new OutboxEmail(UUID.randomUUID(), OutboxEmail.PURCHASE_CONFIRMATION,
            order.id(), order.userId(), order.giftCardName(), order.amount(), 0), Instant.now());
    }
}
