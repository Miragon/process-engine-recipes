package io.miragon.miravelo.damage.adapter.outbound.llm;

import io.miragon.miravelo.damage.domain.NextStep;

/**
 * The answer the model gives, in the JSON shape LangChain4j asks it for; kept apart from the domain's
 * {@code NextStepDecision}, so a change of the domain does not change what the model is asked.
 */
record ModelDecision(NextStep nextStep, String reason) {
}
