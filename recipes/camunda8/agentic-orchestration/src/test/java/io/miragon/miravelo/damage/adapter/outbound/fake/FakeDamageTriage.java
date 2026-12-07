package io.miragon.miravelo.damage.adapter.outbound.fake;

import io.miragon.miravelo.damage.application.port.outbound.DamageTriage;
import io.miragon.miravelo.damage.domain.NextStep;
import io.miragon.miravelo.damage.domain.TriageDecision;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Stands in for the LLM in the tests, under the profile {@code fake}: it decides by keywords, the same way on every
 * run, so the process tests need no model, key or network.
 */
@Component
@Profile("fake")
public class FakeDamageTriage implements DamageTriage {

    private static final Pattern IRREPARABLE_PART = Pattern.compile("\\bframe\\b");
    private static final Pattern REPAIRABLE_PART = Pattern.compile("\\b(brakes?|chain|tyres?|tires?|lights?|gears?|saddle)\\b");

    @Override
    public TriageDecision triage(String coverage, String damageReport) {
        var report = Objects.requireNonNullElse(damageReport, "").toLowerCase(Locale.ROOT);
        if (IRREPARABLE_PART.matcher(report).find()) {
            return new TriageDecision(NextStep.REPLACEMENT_BIKE, "Fake triage: the report mentions the frame.");
        }
        if (REPAIRABLE_PART.matcher(report).find()) {
            return new TriageDecision(NextStep.REPAIR, "Fake triage: the report names a part the workshop repairs.");
        }
        return new TriageDecision(NextStep.SERVICE_TEAM, "Fake triage: the report names no part it knows.");
    }
}
