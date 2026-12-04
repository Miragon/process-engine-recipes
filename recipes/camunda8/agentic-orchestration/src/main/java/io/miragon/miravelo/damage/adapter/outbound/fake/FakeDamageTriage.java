package io.miragon.miravelo.damage.adapter.outbound.fake;

import io.miragon.miravelo.damage.application.port.outbound.DamageTriage;
import io.miragon.miravelo.damage.domain.Remedy;
import io.miragon.miravelo.damage.domain.TriageDecision;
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
public class FakeDamageTriage implements DamageTriage {

    private static final Logger log = LoggerFactory.getLogger(FakeDamageTriage.class);
    private static final Pattern IRREPARABLE_PART = Pattern.compile("\\bframe\\b");
    private static final Pattern REPAIRABLE_PART = Pattern.compile("\\b(brakes?|chain|tyres?|tires?|lights?|gears?|saddle)\\b");

    public FakeDamageTriage() {
        log.warn("FakeDamageTriage decides the remedy by keywords. Activate the profile openai or anthropic to ask an LLM.");
    }

    @Override
    public TriageDecision triage(String coverage, String damageReport) {
        var report = Objects.requireNonNullElse(damageReport, "").toLowerCase(Locale.ROOT);
        if (IRREPARABLE_PART.matcher(report).find()) {
            return new TriageDecision(Remedy.REPLACEMENT_BIKE, "Fake triage: the report mentions the frame.");
        }
        if (REPAIRABLE_PART.matcher(report).find()) {
            return new TriageDecision(Remedy.REPAIR, "Fake triage: the report names a part the workshop repairs.");
        }
        return new TriageDecision(Remedy.SERVICE_TEAM, "Fake triage: the report names no part it knows.");
    }
}
