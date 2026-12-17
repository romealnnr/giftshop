package com.giftshop.backend.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import com.giftshop.backend.checkout.CheckoutProperties;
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

    @BeforeEach
    void setUp() {
        User buyer = mock(User.class);
        when(buyer.email()).thenReturn("buyer@example.com");
        when(userService.getById(buyerId)).thenReturn(buyer);
    }

    @Test
    void sendsTheConfirmationToTheBuyer_withALinkButNoCode() {
        notifier.sendPurchaseConfirmation(buyerId, "Carte Cinéma", new BigDecimal("25.00"));

        ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(sent.capture());
        SimpleMailMessage message = sent.getValue();
        assertThat(message.getTo()).containsExactly("buyer@example.com");
        assertThat(message.getFrom()).isEqualTo("Giftshop <no-reply@giftshop.example>");
        assertThat(message.getText())
            .contains("Carte Cinéma")
            .contains("25,00")
            .contains("https://shop.example/my-cards")
            .doesNotContain("GIFT-");
    }

    @Test
    void aMailFailure_isThrown_soThatTheOutboxRetries() {
        doThrow(new MailSendException("SMTP server unreachable")).when(mailSender).send(any(SimpleMailMessage.class));

        assertThatThrownBy(() -> notifier.sendPurchaseConfirmation(buyerId, "Carte Cinéma", new BigDecimal("25.00")))
            .isInstanceOf(MailSendException.class);
    }
}
