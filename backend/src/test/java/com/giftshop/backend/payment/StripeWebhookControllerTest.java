package com.giftshop.backend.payment;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.giftshop.backend.security.SecurityConfig;
import com.giftshop.backend.user.UserService;

@WebMvcTest(StripeWebhookController.class)
@Import({SecurityConfig.class, StripeConfig.class})
class StripeWebhookControllerTest {

    /** The fake secret of src/test/resources/config/application.properties */
    private static final String SECRET = "whsec_dummy";

    private static final String EVENT = """
        {"id": "evt_test_1", "object": "event", "type": "checkout.session.completed",
         "data": {"object": {"id": "cs_test_1", "object": "checkout.session"}}}
        """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StripeWebhookHandler handler;

    @MockitoBean
    private UserService userService;

    @Test
    void validSignature_isAcceptedWithoutJwt() throws Exception {
        mockMvc.perform(post("/api/stripe/webhook")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Stripe-Signature", sign(EVENT, SECRET, Instant.now()))
                .content(EVENT))
            .andExpect(status().isOk());

        verify(handler).handle(argThat(event -> "evt_test_1".equals(event.getId())));
    }

    @Test
    void signatureWithAnotherSecret_isRejected() throws Exception {
        mockMvc.perform(post("/api/stripe/webhook")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Stripe-Signature", sign(EVENT, "whsec_attacker", Instant.now()))
                .content(EVENT))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(handler);
    }

    @Test
    void modifiedPayload_isRejected() throws Exception {
        String signature = sign(EVENT, SECRET, Instant.now());
        String tampered = EVENT.replace("cs_test_1", "cs_test_2");

        mockMvc.perform(post("/api/stripe/webhook")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Stripe-Signature", signature)
                .content(tampered))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(handler);
    }

    @Test
    void replayedOldEvent_isRejected() throws Exception {
        mockMvc.perform(post("/api/stripe/webhook")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Stripe-Signature", sign(EVENT, SECRET, Instant.now().minusSeconds(600)))
                .content(EVENT))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(handler);
    }

    @Test
    void missingSignature_isRejected() throws Exception {
        mockMvc.perform(post("/api/stripe/webhook")
                .contentType(MediaType.APPLICATION_JSON)
                .content(EVENT))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(handler);
    }

    /** Signs like Stripe: HMAC-SHA256 of "timestamp.payload", in the header "t=...,v1=..." */
    private static String sign(String payload, String secret, Instant timestamp) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(UTF_8), "HmacSHA256"));
        String signedPayload = timestamp.getEpochSecond() + "." + payload;
        String signature = HexFormat.of().formatHex(mac.doFinal(signedPayload.getBytes(UTF_8)));
        return "t=" + timestamp.getEpochSecond() + ",v1=" + signature;
    }
}
