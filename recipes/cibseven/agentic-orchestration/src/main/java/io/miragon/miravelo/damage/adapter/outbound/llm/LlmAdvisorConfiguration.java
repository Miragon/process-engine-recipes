package io.miragon.miravelo.damage.adapter.outbound.llm;

import dev.langchain4j.model.anthropic.AnthropicChatModel;
import dev.langchain4j.model.chat.Capability;
import dev.langchain4j.model.openai.OpenAiChatModel;
import io.miragon.miravelo.damage.application.port.outbound.NextStepAdvisor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * One {@link LlmNextStepAdvisor} per provider profile; both ask for the answer as JSON schema.
 */
@Configuration
public class LlmAdvisorConfiguration {

    @Bean
    @Profile("openai")
    public NextStepAdvisor openAiNextStepAdvisor(OpenAiProperties openAi) {
        return new LlmNextStepAdvisor(OpenAiChatModel.builder()
                .baseUrl(openAi.baseUrl())
                .apiKey(openAi.apiKey())
                .modelName(openAi.model())
                .supportedCapabilities(Capability.RESPONSE_FORMAT_JSON_SCHEMA)
                .strictJsonSchema(true)
                .build());
    }

    @Bean
    @Profile("anthropic")
    public NextStepAdvisor anthropicNextStepAdvisor(AnthropicProperties anthropic) {
        return new LlmNextStepAdvisor(AnthropicChatModel.builder()
                .baseUrl(anthropic.baseUrl())
                .apiKey(anthropic.apiKey())
                .modelName(anthropic.model())
                .supportedCapabilities(Capability.RESPONSE_FORMAT_JSON_SCHEMA)
                .build());
    }
}
