package com.anisha.payflow.payment.assistant;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Payment-support assistant: retrieve the most relevant policy chunks, then
 * ask the LLM to answer using only that context. Questions with no good match
 * are escalated instead of answered, so the assistant never guesses.
 */
public class AssistantService {

    public record Answer(String answer, List<String> sources, boolean escalated, String mode) { }

    static final String SYSTEM_PROMPT = """
            You are a payments support assistant for merchants.
            Answer ONLY from the policy context provided. Quote limits and time windows exactly.
            If the context does not answer the question, reply exactly: ESCALATE.
            Keep the answer under 80 words.""";

    private final PolicyRetriever retriever;
    private final LlmClient llm;
    private final double minScore;

    public AssistantService(PolicyRetriever retriever, LlmClient llm, double minScore) {
        this.retriever = retriever;
        this.llm = llm;
        this.minScore = minScore;
    }

    public Answer ask(String question) {
        List<PolicyRetriever.ScoredChunk> hits = retriever.topK(question, 3);
        if (hits.isEmpty() || hits.get(0).score() < minScore) {
            return new Answer("I could not find this in the payment policies. Escalating to a support agent.",
                    List.of(), true, llm.mode());
        }
        String context = hits.stream()
                .map(h -> "[" + h.chunk().source() + "] " + h.chunk().text())
                .collect(Collectors.joining("\n---\n"));
        String userPrompt = ExtractiveLlmClient.CONTEXT_MARKER + "\n" + context + "\nQUESTION: " + question;
        String output = llm.generate(SYSTEM_PROMPT, userPrompt).strip();
        List<String> sources = hits.stream().map(h -> h.chunk().source()).distinct().toList();
        if (output.equals("ESCALATE")) {
            return new Answer("The policies do not cover this. Escalating to a support agent.", sources, true, llm.mode());
        }
        return new Answer(output, sources, false, llm.mode());
    }
}
