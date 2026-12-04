package io.miragon.miravelo.leasing.adapter.inbound.cibseven;

import io.miragon.miravelo.leasing.application.port.inbound.CheckCreditUseCase;
import org.cibseven.bpm.engine.delegate.DelegateExecution;
import org.cibseven.bpm.engine.delegate.JavaDelegate;
import org.springframework.stereotype.Component;

@Component("checkCreditDelegate")
public class CheckCreditDelegate implements JavaDelegate {

    private final CheckCreditUseCase useCase;

    public CheckCreditDelegate(CheckCreditUseCase useCase) {
        this.useCase = useCase;
    }

    @Override
    public void execute(DelegateExecution execution) {
        useCase.checkCredit(execution.getProcessBusinessKey());
    }
}
