package io.miragon.miravelo.damage.application.port.outbound;

import io.miragon.miravelo.damage.domain.NextStepDecision;

public interface NextStepAdvisor {

    NextStepDecision chooseNextStep(String coverage, String damageReport);
}
