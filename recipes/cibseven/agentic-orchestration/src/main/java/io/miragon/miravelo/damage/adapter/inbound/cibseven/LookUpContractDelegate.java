package io.miragon.miravelo.damage.adapter.inbound.cibseven;

import io.miragon.miravelo.damage.application.service.ContractService;
import org.cibseven.bpm.engine.delegate.DelegateExecution;
import org.cibseven.bpm.engine.delegate.JavaDelegate;
import org.springframework.stereotype.Component;

import static io.miragon.miravelo.damage.adapter.inbound.cibseven.ProcessVariables.CONTRACT_ID;
import static io.miragon.miravelo.damage.adapter.inbound.cibseven.ProcessVariables.COVERAGE;

@Component
public class LookUpContractDelegate implements JavaDelegate {

    private final ContractService contractService;

    public LookUpContractDelegate(ContractService contractService) {
        this.contractService = contractService;
    }

    @Override
    public void execute(DelegateExecution execution) {
        var contractId = (String) execution.getVariable(CONTRACT_ID);
        execution.setVariable(COVERAGE, contractService.lookUpCoverage(contractId));
    }
}
