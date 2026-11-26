package com.anisha.payflow.ledger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class LedgerApiIntegrationTest {

    @Autowired MockMvc mvc;

    private String body(UUID paymentId, String type, String amount, String reference) {
        return body(paymentId, type, amount, reference, "INR");
    }

    private String body(UUID paymentId, String type, String amount, String reference, String currency) {
        return """
                {"paymentId":"%s","type":"%s","amount":%s,"currency":"%s","reference":"%s"}"""
                .formatted(paymentId, type, amount, currency, reference);
    }

    @Test
    void postsTwoBalancedEntriesForCapture() throws Exception {
        UUID paymentId = UUID.randomUUID();
        mvc.perform(post("/api/v1/ledger/transactions").contentType(MediaType.APPLICATION_JSON)
                        .content(body(paymentId, "CAPTURE", "750.00", paymentId + ":capture")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.replayed").value(false))
                .andExpect(jsonPath("$.entries.length()").value(2))
                .andExpect(jsonPath("$.entries[0].direction").value("DEBIT"))
                .andExpect(jsonPath("$.entries[1].direction").value("CREDIT"));
    }

    @Test
    void repeatedReferenceIsIdempotent() throws Exception {
        UUID paymentId = UUID.randomUUID();
        String req = body(paymentId, "CAPTURE", "300.00", paymentId + ":capture");
        mvc.perform(post("/api/v1/ledger/transactions").contentType(MediaType.APPLICATION_JSON).content(req))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/ledger/transactions").contentType(MediaType.APPLICATION_JSON).content(req))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.replayed").value(true));
        mvc.perform(get("/api/v1/ledger/payments/{id}/entries", paymentId))
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void merchantBalanceNetsCapturesAndRefunds() throws Exception {
        UUID paymentId = UUID.randomUUID();
        mvc.perform(post("/api/v1/ledger/transactions").contentType(MediaType.APPLICATION_JSON)
                .content(body(paymentId, "CAPTURE", "1000.00", paymentId + ":capture", "USD")));
        mvc.perform(post("/api/v1/ledger/transactions").contentType(MediaType.APPLICATION_JSON)
                .content(body(paymentId, "REFUND", "250.00", paymentId + ":refund:1", "USD")));
        mvc.perform(get("/api/v1/ledger/payments/{id}/entries", paymentId))
                .andExpect(jsonPath("$.length()").value(4));
        mvc.perform(get("/api/v1/ledger/accounts/merchant_payable/balance").param("currency", "USD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.credits").value(1000.0))
                .andExpect(jsonPath("$.debits").value(250.0))
                .andExpect(jsonPath("$.net").value(750.0));
    }

    @Test
    void rejectsInvalidRequest() throws Exception {
        mvc.perform(post("/api/v1/ledger/transactions").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"CAPTURE\",\"amount\":-5,\"currency\":\"INR\",\"reference\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"));
    }

    @Test
    void rejectsUnknownTransactionType() throws Exception {
        mvc.perform(post("/api/v1/ledger/transactions").contentType(MediaType.APPLICATION_JSON)
                        .content(body(UUID.randomUUID(), "CHARGEBACK", "5.00", "y")))
                .andExpect(status().isBadRequest());
    }
}
