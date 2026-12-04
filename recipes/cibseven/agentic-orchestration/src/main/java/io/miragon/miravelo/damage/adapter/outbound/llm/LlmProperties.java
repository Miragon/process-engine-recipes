package io.miragon.miravelo.damage.adapter.outbound.llm;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("llm")
public record LlmProperties(String baseUrl, String model, String apiKey) {
}
