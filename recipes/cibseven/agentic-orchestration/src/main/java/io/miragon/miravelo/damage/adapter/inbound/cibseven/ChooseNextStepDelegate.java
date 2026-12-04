package io.miragon.miravelo.damage.adapter.inbound.cibseven;

import io.miragon.miravelo.damage.application.port.outbound.NextStepAdvisor;
import org.cibseven.bpm.engine.delegate.DelegateExecution;
import org.cibseven.bpm.engine.delegate.JavaDelegate;
import org.springframework.stereotype.Component;

import static io.miragon.miravelo.damage.adapter.inbound.cibseven.ProcessVariables.COVERAGE;
import static io.miragon.miravelo.damage.adapter.inbound.cibseven.ProcessVariables.DAMAGE_REPORT;
import static io.miragon.miravelo.damage.adapter.inbound.cibseven.ProcessVariables.NEXT_STEP;
import static io.miragon.miravelo.damage.adapter.inbound.cibseven.ProcessVariables.NEXT_STEP_REASON;

@Component
public class ChooseNextStepDelegate implements JavaDelegate {

    private final NextStepAdvisor nextStepAdvisor;

    public ChooseNextStepDelegate(NextStepAdvisor nextStepAdvisor) {
        this.nextStepAdvisor = nextStepAdvisor;
    }

    @Override
    public void execute(DelegateExecution execution) {
        var coverage = (String) execution.getVariable(COVERAGE);
        var damageReport = (String) execution.getVariable(DAMAGE_REPORT);
        var decision = nextStepAdvisor.chooseNextStep(coverage, damageReport);
        execution.setVariable(NEXT_STEP, decision.nextStep().name());
        execution.setVariable(NEXT_STEP_REASON, decision.reason());
    }
}
