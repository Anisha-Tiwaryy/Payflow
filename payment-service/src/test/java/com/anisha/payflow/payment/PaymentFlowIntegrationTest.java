package com.anisha.payflow.payment;

import com.anisha.payflow.payment.ledger.LedgerClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Full Spring context on H2: HTTP -> controller -> service -> JPA, with the ledger microservice mocked. */
@SpringBootTest
@AutoConfigureMockMvc
class PaymentFlowIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockBean LedgerClient ledgerClient;

    @Test
    void authorizeCaptureAndPartialRefund() throws Exception {
        String body = """
                {"customerId":"cust-int","merchantId":"merch-1","amount":1200.00,"currency":"INR"}""";
        String created = mvc.perform(post("/api/v1/payments").header("Idempotency-Key", "int-1")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(json.readTree(created).get("id").asText());

        // retry with the same key must not create a second payment
        mvc.perform(post("/api/v1/payments").header("Idempotency-Key", "int-1")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()));

        mvc.perform(post("/api/v1/payments/{id}/capture", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CAPTURED"));

        String refunded = mvc.perform(post("/api/v1/payments/{id}/refund", id)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 200}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = json.readTree(refunded);
        org.assertj.core.api.Assertions.assertThat(node.get("status").asText()).isEqualTo("PARTIALLY_REFUNDED");
        org.assertj.core.api.Assertions.assertThat(new BigDecimal(node.get("refundedAmount").asText()))
                .isEqualByComparingTo("200");

        verify(ledgerClient).post(eq(id), eq(LedgerClient.EventType.CAPTURE), eq(new BigDecimal("1200.00")),
                eq("INR"), anyString());
    }

    @Test
    void dailyVelocityLimitDeclinesEleventhPayment() throws Exception {
        for (int i = 0; i < 10; i++) {
            mvc.perform(post("/api/v1/payments").header("Idempotency-Key", "vel-" + i)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"customerId\":\"cust-vel\",\"merchantId\":\"m\",\"amount\":10,\"currency\":\"INR\"}"))
                    .andExpect(jsonPath("$.status").value("AUTHORIZED"));
        }
        mvc.perform(post("/api/v1/payments").header("Idempotency-Key", "vel-10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":\"cust-vel\",\"merchantId\":\"m\",\"amount\":10,\"currency\":\"INR\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DECLINED"));
    }

    @Test
    void assistantAnswersFromBundledPolicies() throws Exception {
        mvc.perform(post("/api/v1/assistant/ask").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"How many days do I have to submit dispute evidence?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.escalated").value(false))
                .andExpect(jsonPath("$.sources[0]").value("disputes"));
    }
}
