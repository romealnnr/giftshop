package com.giftshop.backend.checkout;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.giftshop.backend.security.RateLimiter;
import com.giftshop.backend.security.SecurityConfig;
import com.giftshop.backend.user.UserService;

@WebMvcTest(CheckoutController.class)
@Import(SecurityConfig.class)
class CheckoutControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CheckoutService checkoutService;

    @MockitoBean
    private RateLimiter rateLimiter;

    @MockitoBean
    private UserService userService;

    private final UUID userId = UUID.randomUUID();
    private final UUID key = UUID.randomUUID();

    @Test
    void start_returnsThePaymentPage() throws Exception {
        UUID checkoutId = UUID.randomUUID();
        when(checkoutService.start(userId, 1L, key))
            .thenReturn(new CheckoutStarted(checkoutId, "https://checkout.stripe.com/c/pay/1"));

        mockMvc.perform(post("/api/checkouts")
                .with(jwt().jwt(token -> token.subject(userId.toString())))
                .header("Idempotency-Key", key.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"giftCardId\": 1}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.checkoutId").value(checkoutId.toString()))
            .andExpect(jsonPath("$.checkoutUrl").value("https://checkout.stripe.com/c/pay/1"));

        verify(rateLimiter).check(any(), any(), any(Integer.class), any());
    }

    @Test
    void start_returns401_withoutToken() throws Exception {
        mockMvc.perform(post("/api/checkouts")
                .header("Idempotency-Key", key.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"giftCardId\": 1}"))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(checkoutService);
    }

    @Test
    void start_returns400_withoutIdempotencyKey() throws Exception {
        mockMvc.perform(post("/api/checkouts")
                .with(jwt().jwt(token -> token.subject(userId.toString())))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"giftCardId\": 1}"))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(checkoutService);
    }

    @Test
    void start_returns400_whenIdempotencyKeyIsNotAUuid() throws Exception {
        mockMvc.perform(post("/api/checkouts")
                .with(jwt().jwt(token -> token.subject(userId.toString())))
                .header("Idempotency-Key", "not-a-uuid")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"giftCardId\": 1}"))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(checkoutService);
    }

    @Test
    void start_returns400_whenGiftCardIdIsMissing() throws Exception {
        mockMvc.perform(post("/api/checkouts")
                .with(jwt().jwt(token -> token.subject(userId.toString())))
                .header("Idempotency-Key", key.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(checkoutService);
    }

    @Test
    void start_returns422_whenKeyWasUsedForAnotherPurchase() throws Exception {
        when(checkoutService.start(any(), anyLong(), any())).thenThrow(new IdempotencyKeyReusedException());

        mockMvc.perform(post("/api/checkouts")
                .with(jwt().jwt(token -> token.subject(userId.toString())))
                .header("Idempotency-Key", key.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"giftCardId\": 1}"))
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.detail").value("This Idempotency-Key was already used for a different purchase"));
    }

    @Test
    void start_returns502_whenStripeFails() throws Exception {
        when(checkoutService.start(any(), anyLong(), any()))
            .thenThrow(new PaymentProviderException(new RuntimeException("Stripe is down")));

        mockMvc.perform(post("/api/checkouts")
                .with(jwt().jwt(token -> token.subject(userId.toString())))
                .header("Idempotency-Key", key.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"giftCardId\": 1}"))
            .andExpect(status().isBadGateway())
            .andExpect(jsonPath("$.detail").value("The payment provider is unavailable, please try again"));
    }

    @Test
    void getStatus_returnsTheOwnersCheckout() throws Exception {
        UUID checkoutId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        when(checkoutService.getStatus(checkoutId, userId))
            .thenReturn(new CheckoutStatusResponse(checkoutId, CheckoutStatus.COMPLETED, orderId));

        mockMvc.perform(get("/api/checkouts/" + checkoutId)
                .with(jwt().jwt(token -> token.subject(userId.toString()))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("COMPLETED"))
            .andExpect(jsonPath("$.orderId").value(orderId.toString()))
            .andExpect(jsonPath("$.amount").doesNotExist())
            .andExpect(jsonPath("$.checkoutUrl").doesNotExist());
    }

    @Test
    void getStatus_returns404_forAnotherUsersCheckout() throws Exception {
        UUID checkoutId = UUID.randomUUID();
        when(checkoutService.getStatus(checkoutId, userId)).thenThrow(new CheckoutNotFoundException());

        mockMvc.perform(get("/api/checkouts/" + checkoutId)
                .with(jwt().jwt(token -> token.subject(userId.toString()))))
            .andExpect(status().isNotFound());
    }

    @Test
    void getStatus_returns401_withoutToken() throws Exception {
        mockMvc.perform(get("/api/checkouts/" + UUID.randomUUID()))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(checkoutService);
    }
}
