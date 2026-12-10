package io.miragon.miravelo.damage.adapter.inbound.camunda;

import io.camunda.client.annotation.JobWorker;
import io.camunda.client.annotation.Variable;
import io.miragon.miravelo.damage.adapter.process.ProcessVariables;
import io.miragon.miravelo.damage.adapter.process.ServiceTasks;
import io.miragon.miravelo.damage.application.service.RepairService;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class BookRepairWorker {

    private final RepairService repairService;

    public BookRepairWorker(RepairService repairService) {
        this.repairService = repairService;
    }

    @JobWorker(type = ServiceTasks.BOOK_REPAIR)
    public Map<String, Object> bookRepair(@Variable String contractId, @Variable(name = ProcessVariables.DAMAGE_SUMMARY) String damageSummary) {
        return Map.of(ProcessVariables.REPAIR_ORDER_ID, repairService.bookRepair(contractId, damageSummary));
    }
}
