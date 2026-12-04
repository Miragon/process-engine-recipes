package io.miragon.miravelo.damage.adapter.outbound.llm;

import dev.langchain4j.model.chat.Capability;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.service.AiServices;
import io.miragon.miravelo.damage.application.port.outbound.NextStepAdvisor;
import io.miragon.miravelo.damage.domain.NextStepDecision;
import org.springframework.stereotype.Component;

@Component
public class LlmNextStepAdvisor implements NextStepAdvisor {

    private final NextStepAssistant assistant;

    public LlmNextStepAdvisor(LlmProperties llm) {
        var chatModel = OpenAiChatModel.builder()
                .baseUrl(llm.baseUrl())
                .apiKey(llm.apiKey())
                .modelName(llm.model())
                .supportedCapabilities(Capability.RESPONSE_FORMAT_JSON_SCHEMA)
                .strictJsonSchema(true)
                .build();
        this.assistant = AiServices.create(NextStepAssistant.class, chatModel);
    }

    @Override
    public NextStepDecision chooseNextStep(String coverage, String damageReport) {
        return assistant.chooseNextStep(coverage, damageReport);
    }
}
