package io.miragon.miravelo.damage.adapter.inbound.camunda;

import io.camunda.client.annotation.JobWorker;
import io.camunda.client.annotation.Variable;
import io.miragon.miravelo.damage.adapter.process.ServiceTasks;
import io.miragon.miravelo.damage.application.service.ContractService;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class LookUpContractWorker {

    private final ContractService contractService;

    public LookUpContractWorker(ContractService contractService) {
        this.contractService = contractService;
    }

    @JobWorker(type = ServiceTasks.LOOK_UP_CONTRACT)
    public Map<String, Object> lookUpContract(@Variable String contractId) {
        return Map.of("coverage", contractService.lookUpCoverage(contractId));
    }
}
