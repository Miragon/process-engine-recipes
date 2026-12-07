package io.miragon.miravelo.damage.adapter.inbound.cibseven;

import io.miragon.miravelo.damage.application.port.outbound.DamageTriage;
import org.cibseven.bpm.engine.delegate.DelegateExecution;
import org.cibseven.bpm.engine.delegate.JavaDelegate;
import org.springframework.stereotype.Component;

import static io.miragon.miravelo.damage.adapter.inbound.cibseven.ProcessVariables.COVERAGE;
import static io.miragon.miravelo.damage.adapter.inbound.cibseven.ProcessVariables.DAMAGE_REPORT;
import static io.miragon.miravelo.damage.adapter.inbound.cibseven.ProcessVariables.NEXT_STEP;
import static io.miragon.miravelo.damage.adapter.inbound.cibseven.ProcessVariables.TRIAGE_REASON;

@Component
public class TriageDamageDelegate implements JavaDelegate {

    private final DamageTriage damageTriage;

    public TriageDamageDelegate(DamageTriage damageTriage) {
        this.damageTriage = damageTriage;
    }

    @Override
    public void execute(DelegateExecution execution) {
        var coverage = (String) execution.getVariable(COVERAGE);
        var damageReport = (String) execution.getVariable(DAMAGE_REPORT);
        var decision = damageTriage.triage(coverage, damageReport);
        execution.setVariable(NEXT_STEP, decision.nextStep().name());
        execution.setVariable(TRIAGE_REASON, decision.reason());
    }
}
