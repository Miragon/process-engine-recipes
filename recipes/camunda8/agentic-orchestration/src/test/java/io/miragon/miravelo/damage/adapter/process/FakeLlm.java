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
 * Plays an OpenAI-compatible chat completions API for the AI Agent connector: each request gets the next scripted
 * answer as server-sent events, because the connector streams. As an initializer it points
 * {@code llm.ollama.base-url} of the application at itself.
 */
final class FakeLlm implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final String CHAT_COMPLETIONS = "/v1/chat/completions";
    private static final String SCENARIO = "conversation";
    private static final WireMockServer SERVER = startServer();

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        TestPropertySourceUtils.addInlinedPropertiesToEnvironment(context, "llm.ollama.base-url=" + SERVER.baseUrl() + "/v1");
    }

    static void answersInOrder(Answer... answers) {
        SERVER.resetAll();
        for (int index = 0; index < answers.length; index++) {
            var state = index == 0 ? STARTED : "answer-" + index;
            var nextState = index == answers.length - 1 ? "exhausted" : "answer-" + (index + 1);
            SERVER.stubFor(post(urlPathEqualTo(CHAT_COMPLETIONS))
                    .inScenario(SCENARIO)
                    .whenScenarioStateIs(state)
                    .willSetStateTo(nextState)
                    .willReturn(aResponse()
                            .withHeader("Content-Type", "text/event-stream")
                            .withBody(answers[index].asEventStream())));
        }
    }

    static List<String> requestBodies() {
        return SERVER.findAll(anyRequestedFor(urlPathEqualTo(CHAT_COMPLETIONS))).stream()
                .map(LoggedRequest::getBodyAsString)
                .toList();
    }

    static Answer text(String content) {
        return new Answer("""
                {"role": "assistant", "content": %s}""".formatted(jsonString(content)), "stop");
    }

    static Answer toolCall(String toolName, String argumentsJson) {
        return new Answer("""
                {"role": "assistant", "tool_calls": [{"index": 0, "id": "call_%s", "type": "function", \
                "function": {"name": "%s", "arguments": %s}}]}""".formatted(toolName, toolName, jsonString(argumentsJson)),
                "tool_calls");
    }

    /**
     * One answer as the chunks of a stream: the content, the end with the finish reason, and the usage in a chunk of
     * its own with empty choices, as the openai-java client of the connector expects.
     */
    record Answer(String delta, String finishReason) {

        String asEventStream() {
            var content = chunk("""
                    "choices": [{"index": 0, "delta": %s, "finish_reason": null}]""".formatted(delta));
            var end = chunk("""
                    "choices": [{"index": 0, "delta": {}, "finish_reason": "%s"}]""".formatted(finishReason));
            var usage = chunk("""
                    "choices": [], "usage": {"prompt_tokens": 1, "completion_tokens": 1, "total_tokens": 2}""");
            return "data: " + content + "\n\ndata: " + end + "\n\ndata: " + usage + "\n\ndata: [DONE]\n\n";
        }

        private static String chunk(String fields) {
            return """
                    {"id": "chatcmpl-test", "object": "chat.completion.chunk", "created": 1, "model": "test-model", %s}"""
                    .formatted(fields);
        }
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
