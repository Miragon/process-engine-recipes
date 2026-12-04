package io.miragon.miravelo.damage.adapter.inbound.camunda;

import io.camunda.client.annotation.JobWorker;
import io.camunda.client.annotation.Variable;
import io.miragon.miravelo.damage.application.service.RepairService;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class BookRepairWorker {

    private final RepairService repairService;

    public BookRepairWorker(RepairService repairService) {
        this.repairService = repairService;
    }

    @JobWorker(type = "book-repair")
    public Map<String, Object> bookRepair(@Variable String contractId, @Variable String damageSummary) {
        return Map.of("repairOrderId", repairService.bookRepair(contractId, damageSummary));
    }
}
