package com.giftshop.backend.checkout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.giftshop.backend.TestcontainersConfiguration;
import com.giftshop.backend.giftcard.GiftCard;
import com.giftshop.backend.giftcard.GiftCardService;
import com.giftshop.backend.user.UserService;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class CheckoutRepositoryIntegrationTest {

    @Autowired
    private CheckoutRepository repository;

    @Autowired
    private UserService userService;

    @Autowired
    private GiftCardService giftCardService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void savesPendingCheckout_withFrozenPrice() {
        UUID userId = newUser();
        GiftCard card = giftCardService.getById(1L);
        Checkout checkout = Checkout.newPending(userId, card, UUID.randomUUID(), Instant.now());

        assertThat(repository.saveIfIdempotencyKeyIsNew(checkout)).isTrue();

        Checkout saved = repository.findByUserIdAndIdempotencyKey(userId, checkout.idempotencyKey()).orElseThrow();
        assertThat(saved.id()).isEqualTo(checkout.id());
        assertThat(saved.status()).isEqualTo(CheckoutStatus.PENDING);
        assertThat(saved.amount()).isEqualByComparingTo(card.amount());
        assertThat(saved.currency()).isEqualTo("EUR");
        assertThat(saved.stripeSessionId()).isNull();
    }

    @Test
    void refusesSecondCheckout_withSameUserAndIdempotencyKey() {
        UUID userId = newUser();
        UUID key = UUID.randomUUID();
        GiftCard card = giftCardService.getById(1L);

        assertThat(repository.saveIfIdempotencyKeyIsNew(Checkout.newPending(userId, card, key, Instant.now()))).isTrue();
        assertThat(repository.saveIfIdempotencyKeyIsNew(Checkout.newPending(userId, card, key, Instant.now()))).isFalse();

        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM checkouts WHERE idempotency_key = ?", Integer.class, key);
        assertThat(count).isEqualTo(1);
    }

    @Test
    void acceptsSameIdempotencyKey_forDifferentUsers() {
        UUID key = UUID.randomUUID();
        GiftCard card = giftCardService.getById(1L);

        assertThat(repository.saveIfIdempotencyKeyIsNew(Checkout.newPending(newUser(), card, key, Instant.now()))).isTrue();
        assertThat(repository.saveIfIdempotencyKeyIsNew(Checkout.newPending(newUser(), card, key, Instant.now()))).isTrue();
    }

    @Test
    void otherConstraintViolations_areNotMistakenForADuplicateKey() {
        GiftCard unknownCard = new GiftCard(999_999L, "Unknown", "None", new BigDecimal("10.00"));
        Checkout checkout = Checkout.newPending(newUser(), unknownCard, UUID.randomUUID(), Instant.now());

        assertThatThrownBy(() -> repository.saveIfIdempotencyKeyIsNew(checkout))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void attachesStripeSession_onlyOnce() {
        UUID userId = newUser();
        Checkout checkout = Checkout.newPending(userId, giftCardService.getById(1L), UUID.randomUUID(), Instant.now());
        repository.saveIfIdempotencyKeyIsNew(checkout);
        String sessionId = "cs_test_" + UUID.randomUUID();

        assertThat(repository.attachStripeSession(checkout.id(), sessionId, "https://checkout.stripe.com/c/pay/first")).isTrue();
        assertThat(repository.attachStripeSession(checkout.id(), "cs_test_other", "https://checkout.stripe.com/c/pay/other")).isFalse();

        Checkout saved = repository.findByUserIdAndIdempotencyKey(userId, checkout.idempotencyKey()).orElseThrow();
        assertThat(saved.stripeSessionId()).isEqualTo(sessionId);
        assertThat(saved.stripeCheckoutUrl()).isEqualTo("https://checkout.stripe.com/c/pay/first");
    }

    @Test
    void database_refusesCompletedCheckoutWithoutGiftCard() {
        Checkout checkout = Checkout.newPending(newUser(), giftCardService.getById(1L), UUID.randomUUID(), Instant.now());
        repository.saveIfIdempotencyKeyIsNew(checkout);

        assertThatThrownBy(() -> jdbcTemplate.update(
            "UPDATE checkouts SET status = 'COMPLETED' WHERE id = ?", checkout.id()))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void findByIdForUser_hidesOtherUsersCheckouts() {
        UUID owner = newUser();
        Checkout checkout = Checkout.newPending(owner, giftCardService.getById(1L), UUID.randomUUID(), Instant.now());
        repository.saveIfIdempotencyKeyIsNew(checkout);

        assertThat(repository.findByIdForUser(checkout.id(), owner)).isPresent();
        assertThat(repository.findByIdForUser(checkout.id(), newUser())).isEmpty();
    }

    /** A unique user per test: integration tests share the database. */
    private UUID newUser() {
        return userService.register("checkout-" + UUID.randomUUID() + "@example.com", "correct horse battery staple").id();
    }
}
