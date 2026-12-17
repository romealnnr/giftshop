package com.giftshop.backend.checkout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Instant;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.giftshop.backend.TestcontainersConfiguration;
import com.giftshop.backend.giftcard.GiftCardService;
import com.giftshop.backend.notification.PurchaseNotifier;
import com.giftshop.backend.user.UserService;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class CheckoutFulfillmentIntegrationTest {

    @Autowired
    private CheckoutFulfillmentService fulfillment;

    @Autowired
    private CheckoutRepository checkoutRepository;

    @Autowired
    private UserService userService;

    @Autowired
    private GiftCardService giftCardService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /** Never called here (the dispatcher does not run in tests): no SMTP server needed. */
    @MockitoBean
    private PurchaseNotifier purchaseNotifier;

    @Test
    void paidCheckout_createsTheGiftCardAndCompletesTheCheckout() {
        Checkout checkout = pendingCheckout("cs_test_" + UUID.randomUUID());

        fulfillment.onPaymentSucceeded(paid(checkout, 2500L));

        Checkout completed = reload(checkout);
        assertThat(completed.status()).isEqualTo(CheckoutStatus.COMPLETED);
        assertThat(completed.orderId()).isNotNull();
        assertThat(completed.completedAt()).isNotNull();
        assertThat(jdbcTemplate.queryForObject(
            "SELECT amount FROM orders WHERE id = ?", java.math.BigDecimal.class, completed.orderId()))
            .isEqualByComparingTo("25.00");
        assertThat(ordersOf(checkout)).isEqualTo(1);
        assertThat(outboxEmailsOf(checkout)).isEqualTo(1);
    }

    @Test
    void duplicateEvent_doesNotCreateASecondGiftCard() {
        Checkout checkout = pendingCheckout("cs_test_" + UUID.randomUUID());

        fulfillment.onPaymentSucceeded(paid(checkout, 2500L));
        fulfillment.onPaymentSucceeded(paid(checkout, 2500L));

        assertThat(ordersOf(checkout)).isEqualTo(1);
        assertThat(outboxEmailsOf(checkout)).isEqualTo(1);
    }

    @Test
    void concurrentDuplicateEvents_createASingleGiftCard() throws Exception {
        Checkout checkout = pendingCheckout("cs_test_" + UUID.randomUUID());
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<?> first = executor.submit(() -> {
                start.await();
                fulfillment.onPaymentSucceeded(paid(checkout, 2500L));
                return null;
            });
            Future<?> second = executor.submit(() -> {
                start.await();
                fulfillment.onPaymentSucceeded(paid(checkout, 2500L));
                return null;
            });
            start.countDown();
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertThat(ordersOf(checkout)).isEqualTo(1);
        assertThat(reload(checkout).status()).isEqualTo(CheckoutStatus.COMPLETED);
        assertThat(outboxEmailsOf(checkout)).isEqualTo(1);
    }

    @Test
    void wrongAmount_createsNoGiftCard() {
        Checkout checkout = pendingCheckout("cs_test_" + UUID.randomUUID());

        fulfillment.onPaymentSucceeded(paid(checkout, 100L));

        assertThat(reload(checkout).status()).isEqualTo(CheckoutStatus.PENDING);
        assertThat(ordersOf(checkout)).isZero();
        assertThat(outboxEmailsOf(checkout)).isZero();
    }

    @Test
    void anotherStripeSession_createsNoGiftCard() {
        Checkout checkout = pendingCheckout("cs_test_" + UUID.randomUUID());

        fulfillment.onPaymentSucceeded(new PaidCheckout(checkout.id(), "cs_test_other", 2500L, "eur"));

        assertThat(reload(checkout).status()).isEqualTo(CheckoutStatus.PENDING);
        assertThat(ordersOf(checkout)).isZero();
    }

    @Test
    void expiredSession_expiresThePendingCheckout_andAPaidOneStaysCompleted() {
        Checkout expiring = pendingCheckout("cs_test_" + UUID.randomUUID());
        fulfillment.onSessionExpired(expiring.id());
        assertThat(reload(expiring).status()).isEqualTo(CheckoutStatus.EXPIRED);

        Checkout paidCheckout = pendingCheckout("cs_test_" + UUID.randomUUID());
        fulfillment.onPaymentSucceeded(paid(paidCheckout, 2500L));
        fulfillment.onSessionExpired(paidCheckout.id());
        assertThat(reload(paidCheckout).status()).isEqualTo(CheckoutStatus.COMPLETED);
    }

    private Checkout pendingCheckout(String sessionId) {
        UUID userId = userService.register(
            "fulfillment-" + UUID.randomUUID() + "@example.com", "correct horse battery staple").id();
        Checkout checkout = Checkout.newPending(userId, giftCardService.getById(1L), UUID.randomUUID(), Instant.now());
        checkoutRepository.saveIfIdempotencyKeyIsNew(checkout);
        checkoutRepository.attachStripeSession(checkout.id(), sessionId, "https://checkout.stripe.com/c/pay/test");
        return reload(checkout);
    }

    private static PaidCheckout paid(Checkout checkout, long amountMinor) {
        return new PaidCheckout(checkout.id(), checkout.stripeSessionId(), amountMinor, "eur");
    }

    private Checkout reload(Checkout checkout) {
        return checkoutRepository.findByUserIdAndIdempotencyKey(checkout.userId(), checkout.idempotencyKey())
            .orElseThrow();
    }

    /** Confirmation emails waiting in the outbox for this checkout's buyer. */
    private int outboxEmailsOf(Checkout checkout) {
        return jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM email_outbox WHERE user_id = ?", Integer.class, checkout.userId());
    }

    /** Gift cards of this checkout's buyer: each test uses its own user. */
    private int ordersOf(Checkout checkout) {
        return jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM orders WHERE user_id = ?", Integer.class, checkout.userId());
    }
}
