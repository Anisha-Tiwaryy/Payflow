package com.anisha.payflow.payment.assistant;

/**
 * Offline fallback used when Bedrock is disabled: returns the retrieved policy
 * text verbatim, so the answer can never contain anything the policies do not say.
 */
public class ExtractiveLlmClient implements LlmClient {

    static final String CONTEXT_MARKER = "POLICY CONTEXT:";

    @Override
    public String generate(String systemPrompt, String userPrompt) {
        int start = userPrompt.indexOf(CONTEXT_MARKER);
        int end = userPrompt.indexOf("QUESTION:");
        if (start < 0 || end < 0 || end <= start) {
            return "No policy context was provided.";
        }
        String context = userPrompt.substring(start + CONTEXT_MARKER.length(), end).strip();
        String firstChunk = context.split("\\n---\\n")[0].strip();
        return "Per policy: " + firstChunk;
    }

    @Override
    public String mode() {
        return "extractive";
    }
}
