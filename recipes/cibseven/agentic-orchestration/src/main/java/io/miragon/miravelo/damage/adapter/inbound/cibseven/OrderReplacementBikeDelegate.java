package io.miragon.miravelo.damage.adapter.inbound.cibseven;

import io.miragon.miravelo.damage.application.service.ReplacementBikeService;
import org.cibseven.bpm.engine.delegate.DelegateExecution;
import org.cibseven.bpm.engine.delegate.JavaDelegate;
import org.springframework.stereotype.Component;

import static io.miragon.miravelo.damage.adapter.inbound.cibseven.ProcessVariables.CONTRACT_ID;
import static io.miragon.miravelo.damage.adapter.inbound.cibseven.ProcessVariables.REPLACEMENT_ORDER_ID;

@Component
public class OrderReplacementBikeDelegate implements JavaDelegate {

    private final ReplacementBikeService replacementBikeService;

    public OrderReplacementBikeDelegate(ReplacementBikeService replacementBikeService) {
        this.replacementBikeService = replacementBikeService;
    }

    @Override
    public void execute(DelegateExecution execution) {
        var contractId = (String) execution.getVariable(CONTRACT_ID);
        execution.setVariable(REPLACEMENT_ORDER_ID, replacementBikeService.orderReplacementBike(contractId));
    }
}
