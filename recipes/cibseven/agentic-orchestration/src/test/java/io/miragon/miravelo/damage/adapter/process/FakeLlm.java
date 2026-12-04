package io.miragon.miravelo.damage.adapter.process;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.support.TestPropertySourceUtils;

import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static com.github.tomakehurst.wiremock.stubbing.Scenario.STARTED;

/**
 * Plays an OpenAI-compatible chat completions API: each request gets the next scripted answer. As an initializer it
 * points {@code llm.openai.base-url} of the application at itself.
 */
final class FakeLlm implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final String SCENARIO = "conversation";
    private static final WireMockServer SERVER = startServer();

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        TestPropertySourceUtils.addInlinedPropertiesToEnvironment(context, "llm.openai.base-url=" + SERVER.baseUrl() + "/v1");
    }

    static void answersInOrder(String... answers) {
        SERVER.resetAll();
        for (int index = 0; index < answers.length; index++) {
            var state = index == 0 ? STARTED : "answer-" + index;
            var nextState = index == answers.length - 1 ? "exhausted" : "answer-" + (index + 1);
            SERVER.stubFor(post(urlPathEqualTo("/v1/chat/completions"))
                    .inScenario(SCENARIO)
                    .whenScenarioStateIs(state)
                    .willReturn(aResponse()
                            .withHeader("Content-Type", "application/json")
                            .withBody(answers[index]))
                    .willSetStateTo(nextState));
        }
    }

    static List<String> requestBodies() {
        return SERVER.findAll(anyRequestedFor(urlPathEqualTo("/v1/chat/completions"))).stream()
                .map(LoggedRequest::getBodyAsString)
                .toList();
    }

    static String text(String content) {
        return completion("""
                {"role": "assistant", "content": %s}""".formatted(jsonString(content)), "stop");
    }

    static String toolCall(String toolName, String argumentsJson) {
        return completion("""
                {"role": "assistant", "content": null, "tool_calls": [
                  {"id": "call_%s", "type": "function", "function": {"name": "%s", "arguments": %s}}
                ]}""".formatted(toolName, toolName, jsonString(argumentsJson)), "tool_calls");
    }

    private static String completion(String message, String finishReason) {
        return """
                {"id": "chatcmpl-test", "object": "chat.completion", "created": 1, "model": "test-model",
                 "choices": [{"index": 0, "message": %s, "finish_reason": "%s"}],
                 "usage": {"prompt_tokens": 1, "completion_tokens": 1, "total_tokens": 2}}""".formatted(message, finishReason);
    }

    private static String jsonString(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static WireMockServer startServer() {
        var server = new WireMockServer(wireMockConfig().dynamicPort());
        server.start();
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
        return server;
    }
}
