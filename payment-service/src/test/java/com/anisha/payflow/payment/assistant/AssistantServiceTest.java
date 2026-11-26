package com.anisha.payflow.payment.assistant;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AssistantServiceTest {

    private final PolicyRetriever retriever = new PolicyRetriever(List.of(
            new PolicyRetriever.PolicyDoc("refunds",
                    "Refunds are credited to the original payment method within 5 to 7 business days."),
            new PolicyRetriever.PolicyDoc("authorization",
                    "Authorizations expire after 7 days if they are not captured.")));

    @Test
    void extractiveModeAnswersOnlyFromRetrievedPolicy() {
        AssistantService service = new AssistantService(retriever, new ExtractiveLlmClient(), 0.1);
        AssistantService.Answer a = service.ask("When will my customer get the refund?");
        assertThat(a.escalated()).isFalse();
        assertThat(a.answer()).contains("5 to 7 business days");
        assertThat(a.sources()).first().isEqualTo("refunds");
        assertThat(a.mode()).isEqualTo("extractive");
    }

    @Test
    void sendsGroundedPromptToLlmAndReturnsItsAnswer() {
        LlmClient llm = mock(LlmClient.class);
        when(llm.generate(anyString(), anyString())).thenReturn("Uncaptured authorizations expire after 7 days.");
        when(llm.mode()).thenReturn("bedrock:test");
        AssistantService service = new AssistantService(retriever, llm, 0.1);

        AssistantService.Answer a = service.ask("Do authorizations expire if not captured?");

        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(llm).generate(anyString(), prompt.capture());
        assertThat(prompt.getValue()).contains("POLICY CONTEXT:").contains("expire after 7 days")
                .contains("QUESTION: Do authorizations expire");
        assertThat(a.answer()).isEqualTo("Uncaptured authorizations expire after 7 days.");
    }

    @Test
    void escalatesWithoutCallingLlmWhenNothingRelevantIsFound() {
        LlmClient llm = mock(LlmClient.class);
        when(llm.mode()).thenReturn("bedrock:test");
        AssistantService service = new AssistantService(retriever, llm, 0.1);

        AssistantService.Answer a = service.ask("Can you recommend a good laptop?");

        assertThat(a.escalated()).isTrue();
        verify(llm, never()).generate(anyString(), anyString());
    }

    @Test
    void escalatesWhenLlmSaysContextIsInsufficient() {
        LlmClient llm = mock(LlmClient.class);
        when(llm.generate(anyString(), anyString())).thenReturn("ESCALATE");
        when(llm.mode()).thenReturn("bedrock:test");
        AssistantService service = new AssistantService(retriever, llm, 0.1);

        assertThat(service.ask("Are refunds taxed?").escalated()).isTrue();
    }
}
