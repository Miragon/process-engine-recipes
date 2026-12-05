package io.miragon.miravelo.damage.adapter.inbound.cibseven;

import io.miragon.miravelo.damage.application.service.RepairService;
import org.cibseven.bpm.engine.delegate.DelegateExecution;
import org.cibseven.bpm.engine.delegate.JavaDelegate;
import org.springframework.stereotype.Component;

import static io.miragon.miravelo.damage.adapter.inbound.cibseven.ProcessVariables.CONTRACT_ID;
import static io.miragon.miravelo.damage.adapter.inbound.cibseven.ProcessVariables.DAMAGE_SUMMARY;
import static io.miragon.miravelo.damage.adapter.inbound.cibseven.ProcessVariables.REPAIR_ORDER_ID;

@Component
public class BookRepairDelegate implements JavaDelegate {

    private final RepairService repairService;

    public BookRepairDelegate(RepairService repairService) {
        this.repairService = repairService;
    }

    @Override
    public void execute(DelegateExecution execution) {
        var contractId = (String) execution.getVariable(CONTRACT_ID);
        var damageSummary = (String) execution.getVariable(DAMAGE_SUMMARY);
        execution.setVariable(REPAIR_ORDER_ID, repairService.bookRepair(contractId, damageSummary));
    }
}
