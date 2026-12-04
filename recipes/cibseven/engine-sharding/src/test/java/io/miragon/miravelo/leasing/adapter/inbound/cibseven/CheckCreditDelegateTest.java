package io.miragon.miravelo.leasing.adapter.inbound.cibseven;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.miragon.miravelo.leasing.application.port.inbound.CheckCreditUseCase;
import org.cibseven.bpm.engine.delegate.DelegateExecution;
import org.junit.jupiter.api.Test;

class CheckCreditDelegateTest {

    private final CheckCreditUseCase useCase = mock(CheckCreditUseCase.class);
    private final DelegateExecution execution = mock(DelegateExecution.class);
    private final CheckCreditDelegate underTest = new CheckCreditDelegate(useCase);

    @Test
    void checksTheCreditOfTheApplicationInTheBusinessKey() {
        when(execution.getProcessBusinessKey()).thenReturn("APP-1");

        underTest.execute(execution);

        verify(useCase).checkCredit("APP-1");
    }
}
