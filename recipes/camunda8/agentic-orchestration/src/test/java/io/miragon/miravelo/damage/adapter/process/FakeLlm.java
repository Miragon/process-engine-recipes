package io.miragon.miravelo.damage.adapter.process;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.support.TestPropertySourceUtils;

import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static com.github.tomakehurst.wiremock.stubbing.Scenario.STARTED;

/**
 * Plays an OpenAI-compatible chat completions API: each request gets the next scripted answer, as one JSON document
 * or, when the request asks for a stream like the AI Agent connector does, as server-sent events. As an initializer it
 * points {@code llm.base-url} of the application at itself.
 */
final class FakeLlm implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final String CHAT_COMPLETIONS = "/v1/chat/completions";
    private static final String SCENARIO = "conversation";
    private static final WireMockServer SERVER = startServer();

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        TestPropertySourceUtils.addInlinedPropertiesToEnvironment(context, "llm.base-url=" + SERVER.baseUrl() + "/v1");
    }

    static void answersInOrder(Answer... answers) {
        SERVER.resetAll();
        for (int index = 0; index < answers.length; index++) {
            var state = index == 0 ? STARTED : "answer-" + index;
            var nextState = index == answers.length - 1 ? "exhausted" : "answer-" + (index + 1);
            SERVER.stubFor(answerIn(state, nextState)
                    .atPriority(1)
                    .withRequestBody(containing("\"stream\":true"))
                    .willReturn(aResponse()
                            .withHeader("Content-Type", "text/event-stream")
                            .withBody(answers[index].asEventStream())));
            SERVER.stubFor(answerIn(state, nextState)
                    .atPriority(2)
                    .willReturn(aResponse()
                            .withHeader("Content-Type", "application/json")
                            .withBody(answers[index].asCompletion())));
        }
    }

    static List<String> requestBodies() {
        return SERVER.findAll(anyRequestedFor(urlPathEqualTo(CHAT_COMPLETIONS))).stream()
                .map(LoggedRequest::getBodyAsString)
                .toList();
    }

    static Answer text(String content) {
        return new Answer("""
                {"role": "assistant", "content": %s}""".formatted(jsonString(content)), """
                {"role": "assistant", "content": %s}""".formatted(jsonString(content)), "stop");
    }

    static Answer toolCall(String toolName, String argumentsJson) {
        var function = """
                "id": "call_%s", "type": "function", "function": {"name": "%s", "arguments": %s}"""
                .formatted(toolName, toolName, jsonString(argumentsJson));
        return new Answer("""
                {"role": "assistant", "content": null, "tool_calls": [{%s}]}""".formatted(function), """
                {"role": "assistant", "tool_calls": [{"index": 0, %s}]}""".formatted(function), "tool_calls");
    }

    record Answer(String message, String delta, String finishReason) {

        String asCompletion() {
            return """
                    {"id": "chatcmpl-test", "object": "chat.completion", "created": 1, "model": "test-model",
                     "choices": [{"index": 0, "message": %s, "finish_reason": "%s"}],
                     "usage": {"prompt_tokens": 1, "completion_tokens": 1, "total_tokens": 2}}"""
                    .formatted(message, finishReason).replace("\n", "");
        }

        String asEventStream() {
            var chunk = """
                    {"id": "chatcmpl-test", "object": "chat.completion.chunk", "created": 1, "model": "test-model", \
                    "choices": [{"index": 0, "delta": %s, "finish_reason": null}]}""".formatted(delta);
            var end = """
                    {"id": "chatcmpl-test", "object": "chat.completion.chunk", "created": 1, "model": "test-model", \
                    "choices": [{"index": 0, "delta": {}, "finish_reason": "%s"}]}""".formatted(finishReason);
            var usage = """
                    {"id": "chatcmpl-test", "object": "chat.completion.chunk", "created": 1, "model": "test-model", \
                    "choices": [], "usage": {"prompt_tokens": 1, "completion_tokens": 1, "total_tokens": 2}}""";
            return "data: " + chunk.replace("\n", "") + "\n\ndata: " + end + "\n\ndata: " + usage + "\n\ndata: [DONE]\n\n";
        }
    }

    private static MappingBuilder answerIn(String state, String nextState) {
        return post(urlPathEqualTo(CHAT_COMPLETIONS))
                .inScenario(SCENARIO)
                .whenScenarioStateIs(state)
                .willSetStateTo(nextState);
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
