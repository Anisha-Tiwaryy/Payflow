# Testing

## Test suite (66 tests)

| Service | Test class | Type | Tests |
|---|---|---|---|
| payment | `PaymentStatusTest` | Unit (state machine) | 5 |
| payment | `PaymentTest` | Unit (capture/refund money rules) | 10 |
| payment | `RiskEngineTest` | Unit (limits, boundary values) | 6 |
| payment | `PolicyRetrieverTest` | Unit (chunking, ranking, stemming) | 4 |
| payment | `AssistantServiceTest` | Unit with Mockito (grounded prompt, escalation) | 4 |
| payment | `AssistantEvalTest` | Retrieval evaluation on the real policy files | 9 |
| payment | `PaymentServiceTest` | Unit with Mockito (idempotency, ledger calls, failures) | 8 |
| payment | `PaymentControllerTest` | `@WebMvcTest` slice (status codes, validation) | 7 |
| payment | `PaymentFlowIntegrationTest` | `@SpringBootTest` + H2 (end-to-end flow) | 3 |
| ledger | `LedgerBalancerTest` | Unit (double-entry rules) | 5 |
| ledger | `LedgerApiIntegrationTest` | `@SpringBootTest` + H2 (posting, idempotency, balances) | 5 |

Run everything with `mvn -B verify`. GitHub Actions runs the same command on every push and uploads
JaCoCo coverage and Surefire reports as build artifacts.

## How the code was verified while it was written

The build environment used to write this project could not download Maven dependencies, so the
framework-free core (state machine, `Payment` money rules, `RiskEngine`, `PolicyRetriever`,
`AssistantService`, `LedgerBalancer`) was compiled with plain `javac` and exercised by a 30-check
harness that mirrors the unit tests. All 30 checks pass. The Spring layers (controllers, JPA
repositories, integration tests) are verified by the first GitHub Actions run.

## Real bug found in testing

**Paraphrased questions retrieved the wrong policy.** The first retrieval version matched words
literally. Asked "When will the customer receive a refund?", it returned the disputes policy, and
"What is the maximum amount for a single payment?" returned the authorization policy, because the
questions use different words ("receive", "maximum") from the policy text ("credited", "exceed").
In the 7-question evaluation, 2 of 7 questions routed to the wrong policy.

Fix, in `PolicyRetriever`:
1. A small domain query-expansion table (for example "maximum" adds "exceed" and "limit", "receive" adds "credit").
2. The document title is indexed with every chunk, so a "limit" question finds the limits policy.
3. Sublinear term frequency, so a chunk that repeats one word does not outrank a better match.

After the fix all 7 questions route correctly and both off-topic questions are escalated.
`AssistantEvalTest` now locks this behaviour in.

## Known limitations

- **Ledger and payment commit separately.** The ledger post happens before the payment row is saved.
  If the ledger call succeeds and the payment save then fails (for example an optimistic-lock conflict),
  the ledger holds an entry for a capture that was rolled back. Capture retries reuse the same ledger
  reference, so they are not double-posted, but refunds use a new reference each time. The production
  fix is a transactional outbox; it is not implemented here.
- **No authentication** on the APIs. A real deployment would add Spring Security with JWT or mTLS between services.
- **Bedrock path not exercised in CI.** `BedrockLlmClient` uses the Bedrock Converse API but needs AWS
  credentials, so tests use the offline extractive client and a Mockito mock of `LlmClient`.
- **Lexical retrieval.** TF-IDF with query expansion works for the 5 bundled policies; a larger corpus
  should use embeddings (for example Amazon Titan Embeddings through Bedrock).
- **Schema** is created by Hibernate (`ddl-auto: update`). Production would use Flyway migrations.
