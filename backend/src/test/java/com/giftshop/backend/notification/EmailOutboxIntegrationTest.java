package com.giftshop.backend.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import com.giftshop.backend.TestcontainersConfiguration;
import com.giftshop.backend.order.Order;
import com.giftshop.backend.order.OrderService;
import com.giftshop.backend.user.UserService;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class EmailOutboxIntegrationTest {

    private static final String PASSWORD = "correct horse battery staple";

    @Autowired
    private EmailOutbox emailOutbox;

    @Autowired
    private EmailOutboxDispatcher dispatcher;

    @Autowired
    private OrderService orderService;

    @Autowired
    private UserService userService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /** The real email sender is replaced: no SMTP server in tests. */
    @MockitoBean
    private PurchaseNotifier purchaseNotifier;

    @Test
    void sameGiftCard_isEnqueuedOnlyOnce() {
        Order order = paidGiftCard();

        enqueue(order);
        enqueue(order);

        assertThat(outboxRowsOf(order)).isEqualTo(1);
    }

    @Test
    void dueEmail_isSentAndMarkedSent() {
        Order order = paidGiftCard();
        enqueue(order);

        dispatcher.dispatchDueEmails();

        verify(purchaseNotifier).sendPurchaseConfirmation(order.userId(), order.giftCardName(), order.amount());
        assertThat(rowOf(order).get("status")).isEqualTo("SENT");
        assertThat(rowOf(order).get("sent_at")).isNotNull();
    }

    @Test
    void failedEmail_isRetriedLater_notImmediately() {
        Order order = paidGiftCard();
        enqueue(order);
        doThrow(new MailSendException("SMTP server unreachable"))
            .when(purchaseNotifier).sendPurchaseConfirmation(any(), any(), any());

        dispatcher.dispatchDueEmails();
        dispatcher.dispatchDueEmails();

        // Called once: after the failure, the email is not due again for 30 seconds
        verify(purchaseNotifier, times(1)).sendPurchaseConfirmation(eq(order.userId()), any(), any());
        Map<String, Object> row = rowOf(order);
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(row.get("attempts")).isEqualTo(1);
        assertThat(row.get("last_error")).isEqualTo("MailSendException");
        assertThat(((Timestamp) row.get("next_attempt_at")).toInstant()).isAfter(Instant.now());
    }

    @Test
    void emailFailingTooOften_isMarkedFailed() {
        Order order = paidGiftCard();
        enqueue(order);
        jdbcTemplate.update("UPDATE email_outbox SET attempts = ? WHERE order_id = ?",
            EmailOutboxDispatcher.MAX_ATTEMPTS - 1, order.id());
        doThrow(new MailSendException("SMTP server unreachable"))
            .when(purchaseNotifier).sendPurchaseConfirmation(any(), any(), any());

        dispatcher.dispatchDueEmails();

        assertThat(rowOf(order).get("status")).isEqualTo("FAILED");
        assertThat(rowOf(order).get("attempts")).isEqualTo(EmailOutboxDispatcher.MAX_ATTEMPTS);
    }

    @Test
    void concurrentDispatchers_sendEachEmailOnce() throws Exception {
        Order order = paidGiftCard();
        enqueue(order);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<?> first = executor.submit(() -> {
                start.await();
                dispatcher.dispatchDueEmails();
                return null;
            });
            Future<?> second = executor.submit(() -> {
                start.await();
                dispatcher.dispatchDueEmails();
                return null;
            });
            start.countDown();
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        verify(purchaseNotifier, times(1)).sendPurchaseConfirmation(eq(order.userId()), any(), any());
        assertThat(rowOf(order).get("status")).isEqualTo("SENT");
    }

    @Test
    void deletingTheAccount_deletesItsPendingEmails() {
        String email = "outbox-" + UUID.randomUUID() + "@example.com";
        UUID userId = userService.register(email, PASSWORD).id();
        Order order = orderService.create(1L, userId);
        enqueue(order);

        userService.deleteAccount(userId, PASSWORD);

        assertThat(outboxRowsOf(order)).isZero();
    }

    @Test
    void backoff_growsThenIsCappedAtOneHour() {
        assertThat(EmailOutboxDispatcher.backoff(1).toSeconds()).isEqualTo(30);
        assertThat(EmailOutboxDispatcher.backoff(2).toSeconds()).isEqualTo(60);
        assertThat(EmailOutboxDispatcher.backoff(3).toSeconds()).isEqualTo(120);
        assertThat(EmailOutboxDispatcher.backoff(10).toSeconds()).isEqualTo(3600);
    }

    /** A gift card of a new user: each test uses its own data in the shared database. */
    private Order paidGiftCard() {
        UUID userId = userService.register("outbox-" + UUID.randomUUID() + "@example.com", PASSWORD).id();
        return orderService.create(1L, userId);
    }

    private void enqueue(Order order) {
        transactionTemplate.executeWithoutResult(status -> emailOutbox.purchaseConfirmation(order));
    }

    private int outboxRowsOf(Order order) {
        return jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM email_outbox WHERE order_id = ?", Integer.class, order.id());
    }

    private Map<String, Object> rowOf(Order order) {
        return jdbcTemplate.queryForMap("SELECT * FROM email_outbox WHERE order_id = ?", order.id());
    }
}
