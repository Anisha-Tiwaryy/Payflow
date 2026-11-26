package com.anisha.payflow.payment.assistant;

/** Generation step of the RAG pipeline. Implementations: Amazon Bedrock, or an offline extractive fallback. */
public interface LlmClient {
    String generate(String systemPrompt, String userPrompt);

    String mode();
}
