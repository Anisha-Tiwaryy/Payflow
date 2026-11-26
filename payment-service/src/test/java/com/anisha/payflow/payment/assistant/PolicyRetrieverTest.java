package com.anisha.payflow.payment.assistant;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PolicyRetrieverTest {

    private final PolicyRetriever retriever = new PolicyRetriever(List.of(
            new PolicyRetriever.PolicyDoc("refunds", """
                    # Refunds

                    Partial refunds are allowed as long as the total refunded never exceeds the captured amount.

                    Refunds are credited to the original payment method within 5 to 7 business days."""),
            new PolicyRetriever.PolicyDoc("disputes", """
                    Merchants must submit chargeback evidence within 7 calendar days of the dispute notification."""),
            new PolicyRetriever.PolicyDoc("limits", """
                    A single payment cannot exceed 200,000 INR. Supported currencies are INR and USD.""")));

    @Test
    void splitsDocumentsIntoParagraphChunksAndSkipsHeadings() {
        assertThat(retriever.size()).isEqualTo(4);
    }

    @Test
    void ranksTheRelevantChunkFirst() {
        List<PolicyRetriever.ScoredChunk> hits = retriever.topK("How long do refunds take to reach the customer?", 3);
        assertThat(hits.get(0).chunk().text()).contains("5 to 7 business days");
    }

    @Test
    void matchesWordFormsThroughStemming() {
        List<PolicyRetriever.ScoredChunk> hits = retriever.topK("deadline for disputed chargebacks evidence", 1);
        assertThat(hits.get(0).chunk().source()).isEqualTo("disputes");
    }

    @Test
    void returnsNothingForUnrelatedQuestion() {
        assertThat(retriever.topK("weather in Bengaluru tomorrow", 3)).isEmpty();
    }
}
