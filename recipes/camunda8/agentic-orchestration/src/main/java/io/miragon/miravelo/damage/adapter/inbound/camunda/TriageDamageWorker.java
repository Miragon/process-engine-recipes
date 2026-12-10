package io.miragon.miravelo.damage.adapter.inbound.camunda;

import io.camunda.client.annotation.JobWorker;
import io.camunda.client.annotation.Variable;
import io.miragon.miravelo.damage.adapter.process.ServiceTasks;
import io.miragon.miravelo.damage.application.port.outbound.DamageTriage;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class TriageDamageWorker {

    private final DamageTriage damageTriage;

    public TriageDamageWorker(DamageTriage damageTriage) {
        this.damageTriage = damageTriage;
    }

    @JobWorker(type = ServiceTasks.TRIAGE_DAMAGE)
    public Map<String, Object> triageDamage(@Variable String coverage, @Variable String damageReport) {
        var decision = damageTriage.triage(coverage, damageReport);
        return Map.of("nextStep", decision.nextStep().name(), "triageReason", decision.reason());
    }
}
