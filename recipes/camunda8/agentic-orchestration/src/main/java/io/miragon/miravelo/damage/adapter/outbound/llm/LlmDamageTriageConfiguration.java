package io.miragon.miravelo.damage.adapter.outbound.llm;

import dev.langchain4j.model.anthropic.AnthropicChatModel;
import dev.langchain4j.model.chat.Capability;
import dev.langchain4j.model.openai.OpenAiChatModel;
import io.miragon.miravelo.damage.application.port.outbound.DamageTriage;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * The {@link LlmDamageTriage} of the application: Ollama by default, Claude with the profile {@code anthropic}. The
 * tests replace both with a fake under the profile {@code fake}. Both models are asked for the answer as JSON schema.
 */
@Configuration
public class LlmDamageTriageConfiguration {

    /**
     * Ollama speaks the OpenAI-compatible API, so the client is LangChain4j's {@code OpenAiChatModel}: the name
     * stands for the protocol, not for OpenAI as a provider.
     */
    @Bean
    @Profile("!anthropic & !fake")
    public DamageTriage ollamaDamageTriage(OllamaProperties ollama) {
        return new LlmDamageTriage(OpenAiChatModel.builder()
                .baseUrl(ollama.baseUrl())
                .apiKey(ollama.apiKey())
                .modelName(ollama.model())
                .timeout(ollama.timeout())
                .supportedCapabilities(Capability.RESPONSE_FORMAT_JSON_SCHEMA)
                .strictJsonSchema(true)
                .build());
    }

    @Bean
    @Profile("anthropic & !fake")
    public DamageTriage anthropicDamageTriage(AnthropicProperties anthropic) {
        return new LlmDamageTriage(AnthropicChatModel.builder()
                .baseUrl(anthropic.baseUrl())
                .apiKey(anthropic.apiKey())
                .modelName(anthropic.model())
                .supportedCapabilities(Capability.RESPONSE_FORMAT_JSON_SCHEMA)
                .build());
    }
}
