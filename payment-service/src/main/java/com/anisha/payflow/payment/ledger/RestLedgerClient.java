package com.anisha.payflow.payment.ledger;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/** Calls ledger-service over REST. */
@Component
public class RestLedgerClient implements LedgerClient {

    private final RestClient restClient;

    public RestLedgerClient(RestClient.Builder builder,
                            @Value("${payflow.ledger.base-url}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    @Override
    public void post(UUID paymentId, EventType type, BigDecimal amount, String currency, String reference) {
        Map<String, Object> body = Map.of(
                "paymentId", paymentId.toString(),
                "type", type.name(),
                "amount", amount,
                "currency", currency,
                "reference", reference);
        try {
            restClient.post()
                    .uri("/api/v1/ledger/transactions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            throw new LedgerUnavailableException("Ledger post failed for payment " + paymentId, e);
        }
    }
}
