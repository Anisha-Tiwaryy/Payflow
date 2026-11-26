package com.anisha.payflow.payment.assistant;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Retrieval evaluation over the real bundled policy files. Each merchant question
 * must route to the correct policy; an off-topic question must be escalated.
 * Before query expansion and title indexing, 2 of these 7 questions retrieved the wrong policy.
 */
class AssistantEvalTest {

    private static AssistantService assistant() throws IOException {
        Resource[] files = new PathMatchingResourcePatternResolver().getResources("classpath:policies/*.md");
        List<PolicyRetriever.PolicyDoc> docs = new ArrayList<>();
        for (Resource f : files) {
            docs.add(new PolicyRetriever.PolicyDoc(f.getFilename().replace(".md", ""),
                    f.getContentAsString(StandardCharsets.UTF_8)));
        }
        return new AssistantService(new PolicyRetriever(docs), new ExtractiveLlmClient(), 0.12);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "How many days do I have to submit dispute evidence? | disputes",
            "When will the customer receive a refund? | refunds",
            "What is the maximum amount for a single payment? | limits-and-declines",
            "Can I capture more than I authorized? | authorization-and-capture",
            "Which currencies are supported? | limits-and-declines",
            "When is money settled to my bank account? | settlement",
            "What happens if I retry with the same Idempotency-Key? | authorization-and-capture"})
    void routesQuestionToCorrectPolicy(String question, String expectedSource) throws IOException {
        AssistantService.Answer answer = assistant().ask(question);
        assertThat(answer.escalated()).isFalse();
        assertThat(answer.sources().get(0)).isEqualTo(expectedSource);
    }

    @ParameterizedTest
    @CsvSource({"Can you recommend a good laptop?", "What is the capital of France?"})
    void escalatesOffTopicQuestions(String question) throws IOException {
        assertThat(assistant().ask(question).escalated()).isTrue();
    }
}
