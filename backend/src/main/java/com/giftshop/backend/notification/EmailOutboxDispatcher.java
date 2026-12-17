package com.giftshop.backend.notification;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sends the emails of the outbox, and retries the failed ones later.
 *
 * <p>At-least-once delivery: if the email is sent but the server crashes before
 * marking it SENT, it is sent again. A transaction cannot span our database and a
 * mail server, and for a purchase confirmation a rare duplicate is far better
 * than a lost email.
 *
 * <p>Each email is sent inside the transaction that locked it (SKIP LOCKED), so
 * that no other instance can take it meanwhile. The lock lasts at most the SMTP
 * timeouts (a few seconds).
 */
@Component
public class EmailOutboxDispatcher {

    private static final Logger log = LoggerFactory.getLogger(EmailOutboxDispatcher.class);

    static final int MAX_ATTEMPTS = 8;
    static final int BATCH_SIZE = 20;
    static final Duration RETENTION = Duration.ofDays(30);

    private final EmailOutboxRepository repository;
    private final PurchaseNotifier purchaseNotifier;
    private final TransactionTemplate transactionTemplate;

    public EmailOutboxDispatcher(EmailOutboxRepository repository, PurchaseNotifier purchaseNotifier,
                                 TransactionTemplate transactionTemplate) {
        this.repository = repository;
        this.purchaseNotifier = purchaseNotifier;
        this.transactionTemplate = transactionTemplate;
    }

    /** fixedDelay: the next run starts 10 s after the end of the previous one, never overlapping. */
    @Scheduled(fixedDelayString = "${outbox.dispatch-interval}")
    public void dispatchDueEmails() {
        for (int i = 0; i < BATCH_SIZE; i++) {
            Boolean processed = transactionTemplate.execute(status -> dispatchNext(Instant.now()));
            if (!Boolean.TRUE.equals(processed)) {
                return;
            }
        }
    }

    /** Every night: sent emails older than the retention period are deleted. */
    @Scheduled(cron = "${outbox.purge-cron}")
    public void purgeSentEmails() {
        int deleted = repository.deleteSentBefore(Instant.now().minus(RETENTION));
        if (deleted > 0) {
            log.info("Outbox: {} sent emails older than {} days deleted", deleted, RETENTION.toDays());
        }
    }

    /** @return true if an email was processed (sent or rescheduled), false if none was due */
    private boolean dispatchNext(Instant now) {
        Optional<OutboxEmail> claimed = repository.claimNextDue(now);
        if (claimed.isEmpty()) {
            return false;
        }
        OutboxEmail email = claimed.get();
        try {
            purchaseNotifier.sendPurchaseConfirmation(email.userId(), email.giftCardName(), email.amount());
            repository.markSent(email.id(), now);
            log.info("Outbox email {} sent for order {}", email.id(), email.orderId());
        } catch (RuntimeException e) {
            int attempts = email.attempts() + 1;
            // The exception type only: its message may contain the recipient address
            String error = e.getClass().getSimpleName();
            if (attempts >= MAX_ATTEMPTS) {
                repository.markFailed(email.id(), attempts, error);
                log.error("Outbox email {} for order {} failed {} times ({}): manual review needed",
                    email.id(), email.orderId(), attempts, error);
            } else {
                Duration delay = backoff(attempts);
                repository.markRetry(email.id(), attempts, now.plus(delay), error);
                log.warn("Outbox email {} could not be sent ({}): attempt {} of {}, next try in {} s",
                    email.id(), error, attempts, MAX_ATTEMPTS, delay.toSeconds());
            }
        }
        return true;
    }

    /** 30 s, 1 min, 2 min, 4 min... capped at 1 hour: a failing server is not hammered. */
    static Duration backoff(int attempts) {
        long seconds = 30L << Math.min(attempts - 1, 20);
        return Duration.ofSeconds(Math.min(seconds, Duration.ofHours(1).toSeconds()));
    }
}
