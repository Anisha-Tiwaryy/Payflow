package com.anisha.payflow.payment.api;

import com.anisha.payflow.payment.domain.InvalidTransitionException;
import com.anisha.payflow.payment.domain.Payment;
import com.anisha.payflow.payment.domain.PaymentStatus;
import com.anisha.payflow.payment.service.PaymentNotFoundException;
import com.anisha.payflow.payment.service.PaymentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PaymentController.class)
class PaymentControllerTest {

    private static final Instant NOW = Instant.parse("2026-11-26T10:00:00Z");
    private static final String BODY = """
            {"customerId":"cust-1","merchantId":"merch-1","amount":2500.00,"currency":"INR"}""";

    @Autowired MockMvc mvc;
    @MockBean PaymentService service;

    private Payment payment() {
        return Payment.authorized("k1", "cust-1", "merch-1", new BigDecimal("2500"), "INR", NOW);
    }

    @Test
    void createReturns201ForNewPayment() throws Exception {
        when(service.authorize(eq("k1"), any())).thenReturn(new PaymentService.AuthorizeResult(payment(), false));
        mvc.perform(post("/api/v1/payments").header("Idempotency-Key", "k1")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("AUTHORIZED"))
                .andExpect(jsonPath("$.amount").value(2500.00));
    }

    @Test
    void createReturns200ForIdempotentReplay() throws Exception {
        when(service.authorize(eq("k1"), any())).thenReturn(new PaymentService.AuthorizeResult(payment(), true));
        mvc.perform(post("/api/v1/payments").header("Idempotency-Key", "k1")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk());
    }

    @Test
    void missingIdempotencyKeyIsBadRequest() throws Exception {
        mvc.perform(post("/api/v1/payments").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidBodyReturnsFieldErrors() throws Exception {
        String bad = """
                {"customerId":"","merchantId":"merch-1","amount":0,"currency":"inr"}""";
        mvc.perform(post("/api/v1/payments").header("Idempotency-Key", "k1")
                        .contentType(MediaType.APPLICATION_JSON).content(bad))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"));
    }

    @Test
    void unknownPaymentReturns404() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.get(id)).thenThrow(new PaymentNotFoundException(id));
        mvc.perform(get("/api/v1/payments/{id}", id)).andExpect(status().isNotFound());
    }

    @Test
    void illegalStateChangeReturns409() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.capture(eq(id), isNull()))
                .thenThrow(new InvalidTransitionException(PaymentStatus.VOIDED, PaymentStatus.CAPTURED));
        mvc.perform(post("/api/v1/payments/{id}/capture", id)).andExpect(status().isConflict());
    }

    @Test
    void overRefundReturns422() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.refund(eq(id), any())).thenThrow(new IllegalArgumentException("Refund amount exceeds"));
        mvc.perform(post("/api/v1/payments/{id}/refund", id)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 99999}"))
                .andExpect(status().isUnprocessableEntity());
    }
}
