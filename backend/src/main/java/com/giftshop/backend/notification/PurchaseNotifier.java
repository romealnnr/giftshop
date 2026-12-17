package com.giftshop.backend.notification;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import com.giftshop.backend.checkout.CheckoutProperties;
import com.giftshop.backend.user.UserService;

/**
 * Builds and sends the purchase confirmation. Called by the outbox dispatcher,
 * which retries on failure: errors are thrown, not swallowed.
 *
 * <p>The gift code is never sent by email: an email is not a secure channel (it
 * goes through several servers and stays in a mailbox forever). The email says
 * where to find the code, behind the buyer's login.
 */
@Component
public class PurchaseNotifier {

    private final JavaMailSender mailSender;
    private final UserService userService;
    private final CheckoutProperties checkoutProperties;
    private final String from;

    public PurchaseNotifier(JavaMailSender mailSender, UserService userService,
                            CheckoutProperties checkoutProperties,
                            @Value("${notification.from}") String from) {
        this.mailSender = mailSender;
        this.userService = userService;
        this.checkoutProperties = checkoutProperties;
        this.from = from;
    }

    /** The address is read now, not stored in the outbox: always the current one. */
    public void sendPurchaseConfirmation(UUID userId, String giftCardName, BigDecimal amount) {
        String to = userService.getById(userId).email();
        mailSender.send(confirmation(to, giftCardName, amount));
    }

    SimpleMailMessage confirmation(String to, String giftCardName, BigDecimal amount) {
        String formattedAmount = NumberFormat.getCurrencyInstance(Locale.FRANCE).format(amount);
        String myCardsUrl = checkoutProperties.publicUrl() + "/my-cards";

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject("Ta carte cadeau Giftshop est prête");
        message.setText("""
            Bonjour,

            Merci pour ton achat ! Ta carte cadeau est prête :

                %s, %s

            Pour ta sécurité, le code de la carte n'est jamais envoyé par e-mail.
            Tu le trouveras dans ton espace, rubrique « Mes cartes » :

                %s

            Si tu n'es pas à l'origine de cet achat, réponds à cet e-mail.

            L'équipe Giftshop
            """.formatted(giftCardName, formattedAmount, myCardsUrl));
        return message;
    }
}
