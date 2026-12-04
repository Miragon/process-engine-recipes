package io.miragon.miravelo.damage.adapter.inbound.camunda;

import io.camunda.client.annotation.JobWorker;
import io.camunda.client.annotation.Variable;
import io.miragon.miravelo.damage.application.port.outbound.NextStepAdvisor;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class ChooseNextStepWorker {

    private final NextStepAdvisor nextStepAdvisor;

    public ChooseNextStepWorker(NextStepAdvisor nextStepAdvisor) {
        this.nextStepAdvisor = nextStepAdvisor;
    }

    @JobWorker(type = "choose-next-step")
    public Map<String, Object> chooseNextStep(@Variable String coverage, @Variable String damageReport) {
        var decision = nextStepAdvisor.chooseNextStep(coverage, damageReport);
        return Map.of("nextStep", decision.nextStep().name(), "nextStepReason", decision.reason());
    }
}
