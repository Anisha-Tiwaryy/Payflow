# AI-assisted development log

This project was built with an AI coding assistant (Claude). This file records what it was used for
and, more importantly, how its output was checked, because AI-generated code is only useful once it
has been validated.

## What the assistant was used for

| Task | How the output was validated |
|---|---|
| Scaffolding the two Spring Boot services, entities, repositories and controllers | Read every class; checked status codes and validation rules against the API table in the README |
| Writing the money rules in `Payment` and the `RiskEngine` limits | Compiled the framework-free core with `javac` and ran a 30-check harness covering boundaries (exact limit, limit + 0.01, refund of remainder) |
| Generating unit and integration test cases | Checked that each test asserts behaviour, not just that code runs; added boundary cases by hand |
| Building the RAG assistant (retrieval, prompt, escalation rule) | Ran 8 realistic merchant questions against the real policy files and read every retrieved chunk |
| Writing documentation | Checked every number in README and TESTING against the code and test counts |

## Issues caught by validating the AI output

1. **Wrong policy retrieved for paraphrased questions.** The first retriever looked correct and its own
   unit tests passed, but running real merchant questions showed 2 of 7 routing to the wrong policy.
   Fixed with domain query expansion and title indexing (details in TESTING.md).
2. **Validation errors would have returned the wrong error format.** Spring Framework 6.1 reports
   `@Valid` body errors as `HandlerMethodValidationException` when a controller method also has
   constraints on a header. The first version only handled `MethodArgumentNotValidException` and
   relied on `@Validated` AOP validation, which conflicts with the built-in validation. Fixed by
   removing `@Validated` and handling `HandlerMethodValidationException` explicitly.
3. **A test name claimed the wrong behaviour.** A test called "refund before capture is an invalid
   transition" actually triggered the "nothing refundable" amount check first. Renamed so the test
   describes what really happens.
4. **A ledger balance test could not fail.** It checked a USD balance of 0 while every posting in the
   test was INR. Rewritten to post USD entries and assert credits 1000, debits 250, net 750.

## Rule followed

No AI-generated code was accepted without either a test that exercises it or a manual read-through
against the requirement it implements.
