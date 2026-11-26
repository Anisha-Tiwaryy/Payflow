package com.anisha.payflow.payment.assistant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@Configuration
public class AssistantConfig {

    @Bean
    public PolicyRetriever policyRetriever() throws IOException {
        Resource[] files = new PathMatchingResourcePatternResolver().getResources("classpath:policies/*.md");
        List<PolicyRetriever.PolicyDoc> docs = new ArrayList<>();
        for (Resource file : files) {
            String name = file.getFilename() == null ? "policy" : file.getFilename().replace(".md", "");
            docs.add(new PolicyRetriever.PolicyDoc(name, file.getContentAsString(StandardCharsets.UTF_8)));
        }
        return new PolicyRetriever(docs);
    }

    /** Real Amazon Bedrock client, only when payflow.assistant.bedrock.enabled=true and AWS credentials exist. */
    @Bean
    @ConditionalOnProperty(name = "payflow.assistant.bedrock.enabled", havingValue = "true")
    public LlmClient bedrockLlmClient(@Value("${payflow.assistant.bedrock.region}") String region,
                                      @Value("${payflow.assistant.bedrock.model-id}") String modelId) {
        BedrockRuntimeClient client = BedrockRuntimeClient.builder().region(Region.of(region)).build();
        return new BedrockLlmClient(client, modelId);
    }

    @Bean
    @ConditionalOnMissingBean(LlmClient.class)
    public LlmClient extractiveLlmClient() {
        return new ExtractiveLlmClient();
    }

    @Bean
    public AssistantService assistantService(PolicyRetriever retriever, LlmClient llm,
                                             @Value("${payflow.assistant.min-score:0.12}") double minScore) {
        return new AssistantService(retriever, llm, minScore);
    }
}
