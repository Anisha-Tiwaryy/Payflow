package com.anisha.payflow.payment.ledger;

import java.math.BigDecimal;
import java.util.UUID;

/** Port to the ledger-service microservice. */
public interface LedgerClient {

    enum EventType { CAPTURE, REFUND }

    /**
     * Posts a balanced double-entry transaction. {@code reference} is unique per
     * event so the ledger can ignore retries of the same post.
     */
    void post(UUID paymentId, EventType type, BigDecimal amount, String currency, String reference);
}
