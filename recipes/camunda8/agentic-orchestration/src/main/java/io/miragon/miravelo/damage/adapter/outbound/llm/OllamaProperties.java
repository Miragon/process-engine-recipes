package io.miragon.miravelo.damage.adapter.outbound.llm;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Where Ollama listens. Ollama serves the OpenAI-compatible API under {@code /v1}, so any other server with that API
 * works here too.
 */
@ConfigurationProperties("llm.ollama")
public record OllamaProperties(String baseUrl, String model, String apiKey) {
}
