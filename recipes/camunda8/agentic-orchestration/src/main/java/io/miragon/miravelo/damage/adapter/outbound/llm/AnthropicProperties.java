package io.miragon.miravelo.damage.adapter.outbound.llm;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("llm.anthropic")
public record AnthropicProperties(String baseUrl, String model, String apiKey) {
}
