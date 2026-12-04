package io.miragon.miravelo.damage.application.port.outbound;

import io.miragon.miravelo.damage.domain.TriageDecision;

public interface DamageTriage {

    TriageDecision triage(String coverage, String damageReport);
}
