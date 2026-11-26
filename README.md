# PayFlow: Payment Processing Microservices (Java, Spring Boot)

PayFlow is a small payments backend built as two Spring Boot microservices. It covers the core of an
enterprise payments flow: authorize, capture, refund and void a payment, enforce transaction limits
before money moves, record every money movement in a double-entry ledger, and answer merchant support
questions with a retrieval-augmented (RAG) assistant that can call Amazon Bedrock.

## Architecture

```
                 REST (JSON)                         REST (JSON)
 client  ───────────────────►  payment-service  ───────────────────►  ledger-service
                               :8080                                  :8081
                               │  Spring Web, Validation              │  Spring Web, Validation
                               │  Spring Data JPA ──► PostgreSQL      │  Spring Data JPA ──► PostgreSQL
                               │  RiskEngine (limits)                 │  LedgerBalancer (debits = credits)
                               │  Policy assistant (RAG)
                               │     └── Amazon Bedrock (Converse API) or offline fallback
```

| Service | Responsibility |
|---|---|
| `payment-service` | Payment lifecycle REST API, idempotency, risk rules, policy assistant |
| `ledger-service` | Immutable double-entry ledger, idempotent posting, account balances |

## Key design decisions

- **Explicit state machine** (`PaymentStatus`): AUTHORIZED → CAPTURED / VOIDED, CAPTURED → PARTIALLY_REFUNDED / REFUNDED. Illegal moves return HTTP 409.
- **Money rules in the domain object** (`Payment`): capture never exceeds the authorization, refunds never exceed the captured amount, all amounts are `BigDecimal` at scale 2.
- **Idempotency**: every create-payment call needs an `Idempotency-Key` header. A retry with the same key and body returns the stored payment (HTTP 200) instead of charging twice; the same key with a different body is rejected (HTTP 409).
- **Risk rules before authorization** (`RiskEngine`): currency allow-list (INR, USD), 200,000 per transaction, 500,000 per customer per day, 10 payments per customer per day. Declined payments are stored with reason codes.
- **Optimistic locking** (`@Version`) so two concurrent captures of the same payment cannot both succeed.
- **Double-entry ledger**: a capture debits `cash_clearing` and credits `merchant_payable`; a refund reverses it. The ledger rejects any transaction whose debits and credits differ, and ignores a repeated `reference`.
- **RFC 7807 errors**: all failures come back as `ProblemDetail` JSON with the right status (400, 404, 409, 422, 503).
- **Grounded AI assistant**: retrieves the top policy chunks with TF-IDF, sends only those to the model with a "answer only from context, else ESCALATE" prompt, and escalates off-topic questions without calling the model at all.

## REST API

### payment-service (port 8080)

| Method | Path | Notes |
|---|---|---|
| POST | `/api/v1/payments` | Header `Idempotency-Key` required. Body: `customerId`, `merchantId`, `amount`, `currency`. 201 new, 200 replay |
| GET | `/api/v1/payments/{id}` | |
| POST | `/api/v1/payments/{id}/capture` | Optional body `{"amount": 500}`; empty body captures the full amount |
| POST | `/api/v1/payments/{id}/refund` | Optional body `{"amount": 200}`; empty body refunds the remainder |
| POST | `/api/v1/payments/{id}/void` | Releases an uncaptured authorization |
| POST | `/api/v1/assistant/ask` | Body `{"question": "..."}` |

### ledger-service (port 8081)

| Method | Path | Notes |
|---|---|---|
| POST | `/api/v1/ledger/transactions` | Body: `paymentId`, `type` (CAPTURE/REFUND), `amount`, `currency`, `reference` |
| GET | `/api/v1/ledger/payments/{paymentId}/entries` | |
| GET | `/api/v1/ledger/accounts/{account}/balance?currency=INR` | |

## Run it

Requirements: Java 17, Maven 3.9, Docker.

```bash
mvn -B verify                       # build both services and run all tests
docker compose up --build           # PostgreSQL + both services
```

Try a payment:

```bash
curl -s -X POST localhost:8080/api/v1/payments \
  -H "Content-Type: application/json" -H "Idempotency-Key: order-1001" \
  -d '{"customerId":"cust-1","merchantId":"merch-1","amount":2500.00,"currency":"INR"}'

curl -s -X POST localhost:8080/api/v1/payments/<id>/capture
curl -s -X POST localhost:8080/api/v1/payments/<id>/refund -H "Content-Type: application/json" -d '{"amount":500}'
curl -s localhost:8081/api/v1/ledger/payments/<id>/entries
curl -s -X POST localhost:8080/api/v1/assistant/ask -H "Content-Type: application/json" \
  -d '{"question":"How many days do I have to submit dispute evidence?"}'
```

To use Amazon Bedrock for the assistant instead of the offline fallback, see [DEPLOY_AWS.md](DEPLOY_AWS.md).

## Tech stack

Java 17, Spring Boot 3.3 (Web, Data JPA, Validation, Actuator), Hibernate, PostgreSQL, H2 (tests),
AWS SDK for Java v2 (Bedrock Runtime), JUnit 5, Mockito, AssertJ, Spring MockMvc, JaCoCo, Docker Compose,
GitHub Actions.

## More

- [TESTING.md](TESTING.md): test suite, a real bug found during testing, known limitations
- [AI_ASSISTED_DEV.md](AI_ASSISTED_DEV.md): how AI tools were used and how their output was checked
- [DEPLOY_AWS.md](DEPLOY_AWS.md): Bedrock setup and AWS deployment steps

The policy documents under `payment-service/src/main/resources/policies/` are sample merchant policies written
for this project, not any real payment provider's terms.
