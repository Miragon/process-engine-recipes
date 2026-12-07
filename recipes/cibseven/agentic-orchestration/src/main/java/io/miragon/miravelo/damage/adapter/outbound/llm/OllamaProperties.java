package io.miragon.miravelo.damage.adapter.outbound.llm;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Where Ollama listens. Ollama serves the OpenAI-compatible API under {@code /v1}, so any other server with that API
 * works here too. {@code timeout} bounds one model call; it stays below the five-minute lock time of the job executor.
 */
@ConfigurationProperties("llm.ollama")
public record OllamaProperties(String baseUrl, String model, String apiKey, Duration timeout) {
}
