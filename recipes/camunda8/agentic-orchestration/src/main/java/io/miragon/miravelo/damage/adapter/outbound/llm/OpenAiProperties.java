package io.miragon.miravelo.damage.adapter.outbound.llm;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("llm.openai")
public record OpenAiProperties(String baseUrl, String model, String apiKey) {
}
