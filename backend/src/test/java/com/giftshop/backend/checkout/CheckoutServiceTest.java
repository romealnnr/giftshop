package com.giftshop.backend.checkout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.giftshop.backend.giftcard.GiftCard;
import com.giftshop.backend.giftcard.GiftCardService;
import com.giftshop.backend.user.UserService;

class CheckoutServiceTest {

    private static final GiftCard CINEMA = new GiftCard(1L, "Carte Cinéma", "Loisirs", new BigDecimal("25.00"));

    private CheckoutRepository repository;
    private GiftCardService giftCardService;
    private UserService userService;
    private PaymentGateway paymentGateway;
    private CheckoutService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID key = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        repository = mock(CheckoutRepository.class);
        giftCardService = mock(GiftCardService.class);
        userService = mock(UserService.class);
        paymentGateway = mock(PaymentGateway.class);
        service = new CheckoutService(repository, giftCardService, userService, paymentGateway);
        when(giftCardService.getById(1L)).thenReturn(CINEMA);
    }

    @Test
    void newPurchase_savesCheckoutThenOpensPaymentPage() {
        when(repository.findByUserIdAndIdempotencyKey(userId, key)).thenReturn(Optional.empty());
        when(repository.saveIfIdempotencyKeyIsNew(any())).thenReturn(true);
        when(paymentGateway.createPaymentSession(any(), anyString()))
            .thenReturn(new PaymentSession("cs_test_1", "https://checkout.stripe.com/c/pay/1"));

        CheckoutStarted started = service.start(userId, 1L, key);

        ArgumentCaptor<Checkout> saved = ArgumentCaptor.forClass(Checkout.class);
        verify(repository).saveIfIdempotencyKeyIsNew(saved.capture());
        assertThat(saved.getValue().amount()).isEqualByComparingTo("25.00");
        assertThat(saved.getValue().status()).isEqualTo(CheckoutStatus.PENDING);
        verify(repository).attachStripeSession(saved.getValue().id(), "cs_test_1", "https://checkout.stripe.com/c/pay/1");
        assertThat(started.checkoutId()).isEqualTo(saved.getValue().id());
        assertThat(started.checkoutUrl()).isEqualTo("https://checkout.stripe.com/c/pay/1");
    }

    @Test
    void sameKey_withPaymentPage_returnsItWithoutCallingStripe() {
        Checkout existing = pending(1L, "https://checkout.stripe.com/c/pay/existing");
        when(repository.findByUserIdAndIdempotencyKey(userId, key)).thenReturn(Optional.of(existing));

        CheckoutStarted started = service.start(userId, 1L, key);

        assertThat(started.checkoutUrl()).isEqualTo("https://checkout.stripe.com/c/pay/existing");
        verifyNoInteractions(paymentGateway);
        verify(repository, never()).saveIfIdempotencyKeyIsNew(any());
    }

    @Test
    void sameKey_forAnotherGiftCard_isRejected() {
        when(repository.findByUserIdAndIdempotencyKey(userId, key))
            .thenReturn(Optional.of(pending(2L, "https://checkout.stripe.com/c/pay/other")));

        assertThatThrownBy(() -> service.start(userId, 1L, key))
            .isInstanceOf(IdempotencyKeyReusedException.class);
        verifyNoInteractions(paymentGateway);
    }

    @Test
    void sameKey_afterCompletion_isRejected() {
        Checkout completed = new Checkout(UUID.randomUUID(), userId, 1L, new BigDecimal("25.00"), "EUR", key,
            CheckoutStatus.COMPLETED, "cs_test_1", "https://checkout.stripe.com/c/pay/1",
            UUID.randomUUID(), Instant.now(), Instant.now());
        when(repository.findByUserIdAndIdempotencyKey(userId, key)).thenReturn(Optional.of(completed));

        assertThatThrownBy(() -> service.start(userId, 1L, key))
            .isInstanceOf(CheckoutNotPendingException.class);
    }

    @Test
    void sameKey_withoutPaymentPage_reopensItForTheSameCheckout() {
        Checkout withoutSession = pending(1L, null);
        when(repository.findByUserIdAndIdempotencyKey(userId, key)).thenReturn(Optional.of(withoutSession));
        when(paymentGateway.createPaymentSession(any(), anyString()))
            .thenReturn(new PaymentSession("cs_test_1", "https://checkout.stripe.com/c/pay/1"));

        service.start(userId, 1L, key);

        verify(paymentGateway).createPaymentSession(withoutSession, "Carte Cinéma");
        verify(repository, never()).saveIfIdempotencyKeyIsNew(any());
    }

    @Test
    void concurrentRequestSavedFirst_continuesWithItsCheckout() {
        Checkout winner = pending(1L, "https://checkout.stripe.com/c/pay/winner");
        when(repository.findByUserIdAndIdempotencyKey(userId, key))
            .thenReturn(Optional.empty())
            .thenReturn(Optional.of(winner));
        when(repository.saveIfIdempotencyKeyIsNew(any())).thenReturn(false);

        CheckoutStarted started = service.start(userId, 1L, key);

        assertThat(started.checkoutId()).isEqualTo(winner.id());
        verifyNoInteractions(paymentGateway);
    }

    @Test
    void inactiveUser_neverReachesStripe() {
        doThrow(new IllegalStateException("inactive")).when(userService).requireActiveUser(userId);

        assertThatThrownBy(() -> service.start(userId, 1L, key))
            .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(repository, paymentGateway);
    }

    private Checkout pending(Long giftCardId, String checkoutUrl) {
        return new Checkout(UUID.randomUUID(), userId, giftCardId, new BigDecimal("25.00"), "EUR", key,
            CheckoutStatus.PENDING, checkoutUrl == null ? null : "cs_test_1", checkoutUrl,
            null, Instant.now(), null);
    }
}
