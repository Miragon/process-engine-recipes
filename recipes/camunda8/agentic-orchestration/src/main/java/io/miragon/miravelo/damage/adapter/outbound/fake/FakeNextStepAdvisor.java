package io.miragon.miravelo.damage.adapter.outbound.fake;

import io.miragon.miravelo.damage.application.port.outbound.NextStepAdvisor;
import io.miragon.miravelo.damage.domain.NextStep;
import io.miragon.miravelo.damage.domain.NextStepDecision;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Stands in for the LLM when no LLM profile is active: it decides by keywords, the same way on every run, so the
 * application runs and is tested without a model, a key or network.
 */
@Component
@Profile("!openai & !anthropic")
public class FakeNextStepAdvisor implements NextStepAdvisor {

    private static final Logger log = LoggerFactory.getLogger(FakeNextStepAdvisor.class);
    private static final Pattern IRREPARABLE_PART = Pattern.compile("\\bframe\\b");
    private static final Pattern REPAIRABLE_PART = Pattern.compile("\\b(brakes?|chain|tyres?|tires?|lights?|gears?|saddle)\\b");

    public FakeNextStepAdvisor() {
        log.warn("FakeNextStepAdvisor decides the next step by keywords. Activate the profile openai or anthropic to ask an LLM.");
    }

    @Override
    public NextStepDecision chooseNextStep(String coverage, String damageReport) {
        var report = Objects.requireNonNullElse(damageReport, "").toLowerCase(Locale.ROOT);
        if (IRREPARABLE_PART.matcher(report).find()) {
            return new NextStepDecision(NextStep.ORDER_REPLACEMENT_BIKE, "Fake advisor: the report mentions the frame.");
        }
        if (REPAIRABLE_PART.matcher(report).find()) {
            return new NextStepDecision(NextStep.BOOK_REPAIR, "Fake advisor: the report names a part the workshop repairs.");
        }
        return new NextStepDecision(NextStep.ASK_SERVICE_TEAM, "Fake advisor: the report names no part it knows.");
    }
}
