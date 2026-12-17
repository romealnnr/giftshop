package com.giftshop.backend.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import com.giftshop.backend.checkout.CheckoutProperties;
import com.giftshop.backend.order.Order;
import com.giftshop.backend.user.User;
import com.giftshop.backend.user.UserService;

class PurchaseNotifierTest {

    private final JavaMailSender mailSender = mock(JavaMailSender.class);
    private final UserService userService = mock(UserService.class);
    private final PurchaseNotifier notifier = new PurchaseNotifier(
        mailSender, userService,
        new CheckoutProperties("https://shop.example", Duration.ofHours(1)),
        "Giftshop <no-reply@giftshop.example>");

    private final UUID buyerId = UUID.randomUUID();
    private final Order order = new Order(UUID.randomUUID(), buyerId, 1L, "Carte Cinéma",
        new BigDecimal("25.00"), "GIFT-SECRET-CODE-1234", Instant.now());

    @Test
    void sendsTheConfirmationToTheBuyer_withALinkButNeverTheCode() {
        User buyer = mock(User.class);
        when(buyer.email()).thenReturn("buyer@example.com");
        when(userService.getById(buyerId)).thenReturn(buyer);

        notifier.giftCardPurchased(order);

        ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(sent.capture());
        SimpleMailMessage message = sent.getValue();
        assertThat(message.getTo()).containsExactly("buyer@example.com");
        assertThat(message.getFrom()).isEqualTo("Giftshop <no-reply@giftshop.example>");
        assertThat(message.getText())
            .contains("Carte Cinéma")
            .contains("25,00")
            .contains("https://shop.example/my-cards")
            .doesNotContain("GIFT-SECRET-CODE-1234");
    }

    @Test
    void aMailFailure_isLoggedNotThrown() {
        User buyer = mock(User.class);
        when(buyer.email()).thenReturn("buyer@example.com");
        when(userService.getById(buyerId)).thenReturn(buyer);
        doThrow(new MailSendException("SMTP server unreachable")).when(mailSender).send(any(SimpleMailMessage.class));

        assertThatCode(() -> notifier.giftCardPurchased(order)).doesNotThrowAnyException();
    }

    @Test
    void anOrderWithoutBuyer_sendsNothing() {
        Order anonymized = new Order(UUID.randomUUID(), null, 1L, "Carte Cinéma",
            new BigDecimal("25.00"), "GIFT-SECRET-CODE-1234", Instant.now());

        notifier.giftCardPurchased(anonymized);

        verifyNoInteractions(mailSender, userService);
    }
}
