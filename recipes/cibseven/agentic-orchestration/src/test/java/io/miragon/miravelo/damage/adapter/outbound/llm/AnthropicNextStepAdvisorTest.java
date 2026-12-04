package io.miragon.miravelo.damage.adapter.outbound.llm;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import io.miragon.miravelo.damage.application.port.outbound.NextStepAdvisor;
import io.miragon.miravelo.damage.domain.NextStep;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

class AnthropicNextStepAdvisorTest {

    @RegisterExtension
    static WireMockExtension anthropic = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    private final NextStepAdvisor underTest = new LlmAdvisorConfiguration()
            .anthropicNextStepAdvisor(new AnthropicProperties(anthropic.baseUrl() + "/v1/", "test-model", "test-key"));

    @Test
    void asksClaudeForTheNextStepWithAJsonSchemaAndReadsTheDecision() {
        anthropic.stubFor(post(urlPathEqualTo("/v1/messages")).willReturn(okJson("""
                {"id": "msg_1", "type": "message", "role": "assistant", "model": "test-model",
                 "content": [{"type": "text",
                   "text": "{\\"nextStep\\": \\"ORDER_REPLACEMENT_BIKE\\", \\"reason\\": \\"A cracked frame cannot be repaired.\\"}"}],
                 "stop_reason": "end_turn", "usage": {"input_tokens": 1, "output_tokens": 1}}""")));

        var decision = underTest.chooseNextStep("Repairs are covered.", "The frame is cracked.");

        assertThat(decision.nextStep()).isEqualTo(NextStep.ORDER_REPLACEMENT_BIKE);
        assertThat(decision.reason()).isEqualTo("A cracked frame cannot be repaired.");
        anthropic.verify(postRequestedFor(urlPathEqualTo("/v1/messages"))
                .withHeader("x-api-key", equalTo("test-key"))
                .withRequestBody(containing("json_schema"))
                .withRequestBody(containing("<report>The frame is cracked.</report>")));
    }
}
