package com.giftshop.backend.notification;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Plain SQL with JdbcTemplate: SKIP LOCKED and ON CONFLICT are PostgreSQL features,
 * clearer written directly than through JPA.
 */
@Repository
public class EmailOutboxRepository {

    private static final RowMapper<OutboxEmail> MAPPER = (rs, rowNum) -> new OutboxEmail(
        rs.getObject("id", UUID.class),
        rs.getString("type"),
        rs.getObject("order_id", UUID.class),
        rs.getObject("user_id", UUID.class),
        rs.getString("gift_card_name"),
        rs.getBigDecimal("amount"),
        rs.getInt("attempts"));

    private final JdbcTemplate jdbc;

    public EmailOutboxRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** @return false if this email was already enqueued (same type and order) */
    public boolean enqueue(OutboxEmail email, Instant now) {
        return jdbc.update("""
            INSERT INTO email_outbox (id, type, order_id, user_id, gift_card_name, amount,
                                      status, attempts, next_attempt_at, created_at)
            VALUES (?, ?, ?, ?, ?, ?, 'PENDING', 0, ?, ?)
            ON CONFLICT (type, order_id) DO NOTHING
            """,
            email.id(), email.type(), email.orderId(), email.userId(), email.giftCardName(),
            email.amount(), Timestamp.from(now), Timestamp.from(now)) == 1;
    }

    /**
     * Takes the next due email and locks it until the end of the transaction.
     * SKIP LOCKED: an email locked by another instance is skipped, so several
     * instances of the application never send the same email.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<OutboxEmail> claimNextDue(Instant now) {
        List<OutboxEmail> due = jdbc.query("""
            SELECT id, type, order_id, user_id, gift_card_name, amount, attempts
              FROM email_outbox
             WHERE status = 'PENDING' AND next_attempt_at <= ?
             ORDER BY next_attempt_at
             LIMIT 1
               FOR UPDATE SKIP LOCKED
            """, MAPPER, Timestamp.from(now));
        return due.stream().findFirst();
    }

    public void markSent(UUID id, Instant now) {
        jdbc.update("UPDATE email_outbox SET status = 'SENT', sent_at = ?, last_error = NULL WHERE id = ?",
            Timestamp.from(now), id);
    }

    public void markRetry(UUID id, int attempts, Instant nextAttemptAt, String error) {
        jdbc.update("UPDATE email_outbox SET attempts = ?, next_attempt_at = ?, last_error = ? WHERE id = ?",
            attempts, Timestamp.from(nextAttemptAt), error, id);
    }

    public void markFailed(UUID id, int attempts, String error) {
        jdbc.update("UPDATE email_outbox SET status = 'FAILED', attempts = ?, last_error = ? WHERE id = ?",
            attempts, error, id);
    }

    /** Sent emails are not kept forever: no history that serves no purpose (GDPR). */
    public int deleteSentBefore(Instant cutoff) {
        return jdbc.update("DELETE FROM email_outbox WHERE status = 'SENT' AND sent_at < ?",
            Timestamp.from(cutoff));
    }
}
