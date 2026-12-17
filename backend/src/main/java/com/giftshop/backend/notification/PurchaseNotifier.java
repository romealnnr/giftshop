package com.giftshop.backend.notification;

import java.text.NumberFormat;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import com.giftshop.backend.checkout.CheckoutProperties;
import com.giftshop.backend.order.Order;
import com.giftshop.backend.user.User;
import com.giftshop.backend.user.UserService;

/**
 * Tells the buyer that their gift card is ready.
 *
 * <p>The gift code is never sent by email: an email is not a secure channel (it
 * goes through several servers and stays in a mailbox forever). The email says
 * where to find the code, behind the buyer's login.
 */
@Component
public class PurchaseNotifier {

    private static final Logger log = LoggerFactory.getLogger(PurchaseNotifier.class);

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

    /**
     * Sends the purchase confirmation. Never throws: the gift card already exists,
     * a failed email must not turn into an error for the caller.
     */
    public void giftCardPurchased(Order order) {
        if (order.userId() == null) {
            return;
        }
        try {
            User buyer = userService.getById(order.userId());
            mailSender.send(confirmation(buyer.email(), order));
            log.info("Purchase confirmation sent for order {}", order.id());
        } catch (RuntimeException e) {
            // MailException (SMTP down, timeout) is a RuntimeException, like an unknown user.
            // Neither the address (personal data) nor the exception message, which may contain it
            log.error("Purchase confirmation could not be sent for order {}: {}",
                order.id(), e.getClass().getSimpleName());
        }
    }

    SimpleMailMessage confirmation(String to, Order order) {
        String amount = NumberFormat.getCurrencyInstance(Locale.FRANCE).format(order.amount());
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
            """.formatted(order.giftCardName(), amount, myCardsUrl));
        return message;
    }
}
