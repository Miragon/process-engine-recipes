package io.miragon.miravelo.damage.adapter.outbound.llm;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.output.OutputParsingException;
import io.miragon.miravelo.damage.application.port.outbound.DamageTriage;
import io.miragon.miravelo.damage.domain.NextStep;
import io.miragon.miravelo.damage.domain.TriageDecision;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;

/**
 * Asks a chat model for the next step. An answer that names no valid next step goes to the service team; a failing call
 * fails the job, so the engine retries it and shows an incident.
 */
public class LlmDamageTriage implements DamageTriage {

    private static final Logger log = LoggerFactory.getLogger(LlmDamageTriage.class);
    private static final TriageDecision UNREADABLE_ANSWER = new TriageDecision(NextStep.SERVICE_TEAM,
            "The model's answer named no valid next step.");

    private final DamageTriageAssistant assistant;

    public LlmDamageTriage(ChatModel chatModel) {
        this.assistant = AiServices.create(DamageTriageAssistant.class, chatModel);
    }

    @Override
    public TriageDecision triage(String coverage, String damageReport) {
        try {
            var answer = assistant.triage(coverage, withoutTags(damageReport));
            if (answer == null || answer.nextStep() == null) {
                return UNREADABLE_ANSWER;
            }
            return new TriageDecision(answer.nextStep(), answer.reason());
        } catch (OutputParsingException unreadable) {
            log.warn("The model's answer could not be read: {}", unreadable.getMessage());
            return UNREADABLE_ANSWER;
        }
    }

    /**
     * The report goes into a {@code <report>} block; without angle brackets it cannot close that block.
     */
    private static String withoutTags(String damageReport) {
        return Objects.requireNonNullElse(damageReport, "").replaceAll("[<>]", "");
    }
}
