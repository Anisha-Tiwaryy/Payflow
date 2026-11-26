package com.anisha.payflow.payment.assistant;

import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;
import software.amazon.awssdk.services.bedrockruntime.model.ContentBlock;
import software.amazon.awssdk.services.bedrockruntime.model.ConversationRole;
import software.amazon.awssdk.services.bedrockruntime.model.ConverseRequest;
import software.amazon.awssdk.services.bedrockruntime.model.ConverseResponse;
import software.amazon.awssdk.services.bedrockruntime.model.InferenceConfiguration;
import software.amazon.awssdk.services.bedrockruntime.model.Message;
import software.amazon.awssdk.services.bedrockruntime.model.SystemContentBlock;

/** Generates grounded answers with the Amazon Bedrock Converse API. */
public class BedrockLlmClient implements LlmClient {

    private final BedrockRuntimeClient client;
    private final String modelId;

    public BedrockLlmClient(BedrockRuntimeClient client, String modelId) {
        this.client = client;
        this.modelId = modelId;
    }

    @Override
    public String generate(String systemPrompt, String userPrompt) {
        ConverseRequest request = ConverseRequest.builder()
                .modelId(modelId)
                .system(SystemContentBlock.fromText(systemPrompt))
                .messages(Message.builder()
                        .role(ConversationRole.USER)
                        .content(ContentBlock.fromText(userPrompt))
                        .build())
                .inferenceConfig(InferenceConfiguration.builder().maxTokens(400).temperature(0.0f).build())
                .build();
        ConverseResponse response = client.converse(request);
        return response.output().message().content().get(0).text();
    }

    @Override
    public String mode() {
        return "bedrock:" + modelId;
    }
}
