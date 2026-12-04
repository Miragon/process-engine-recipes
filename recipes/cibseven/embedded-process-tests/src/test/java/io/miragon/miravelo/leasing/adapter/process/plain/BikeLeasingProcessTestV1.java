package io.miragon.miravelo.leasing.adapter.process.plain;

import static org.cibseven.bpm.engine.test.assertions.bpmn.BpmnAwareTests.assertThat;
import static org.cibseven.bpm.engine.test.assertions.bpmn.BpmnAwareTests.execute;
import static org.cibseven.bpm.engine.test.assertions.bpmn.BpmnAwareTests.init;
import static org.cibseven.bpm.engine.test.assertions.bpmn.BpmnAwareTests.job;
import static org.cibseven.bpm.engine.test.assertions.bpmn.BpmnAwareTests.processInstanceQuery;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.miragon.miravelo.leasing.application.port.inbound.AutoApproveApplicationUseCase;
import io.miragon.miravelo.leasing.application.port.inbound.HandOverBikeUseCase;
import io.miragon.miravelo.leasing.application.port.inbound.OrderBikeUseCase;
import io.miragon.miravelo.leasing.application.port.inbound.SendApprovalReminderUseCase;
import io.miragon.miravelo.leasing.application.port.outbound.LeasingProcess;
import java.util.UUID;
import org.cibseven.bpm.engine.ProcessEngine;
import org.cibseven.bpm.engine.runtime.ProcessInstance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@ActiveProfiles("test")
class BikeLeasingProcessTestV1 {

    private final String applicationId = UUID.randomUUID().toString();

    @Autowired
    private ProcessEngine processEngine;

    @Autowired
    private LeasingProcess leasingProcess;

    @MockitoBean
    private AutoApproveApplicationUseCase autoApproveApplicationUseCase;

    @MockitoBean
    private SendApprovalReminderUseCase sendApprovalReminderUseCase;

    @MockitoBean
    private OrderBikeUseCase orderBikeUseCase;

    @MockitoBean
    private HandOverBikeUseCase handOverBikeUseCase;

    @BeforeEach
    void setUp() {
        init(processEngine);
        when(orderBikeUseCase.orderBike(applicationId)).thenReturn("ORDER-1");
    }

    @Test
    void lowContractValueIsApprovedAutomatically() {
        ProcessInstance leasing = startLeasing(500);
        execute(job("startEvent_leasingRequestReceived", leasing));

        execute(job("serviceTask_autoApprove", leasing));
        leasingProcess.prepareContract(applicationId);
        execute(job("userTask_prepareContract", leasing));
        execute(job("serviceTask_orderBike", leasing));
        execute(job("serviceTask_handOver", leasing));

        assertThat(leasing).isEnded()
                .hasPassedInOrder(
                        "startEvent_leasingRequestReceived",
                        "gateway_contractValue",
                        "serviceTask_autoApprove",
                        "gateway_approvalMerge",
                        "userTask_prepareContract",
                        "serviceTask_orderBike",
                        "serviceTask_handOver",
                        "endEvent_leasingActive")
                .hasNotPassed("userTask_approveApplication");
        verify(autoApproveApplicationUseCase).autoApprove(applicationId);
        verify(handOverBikeUseCase).handOver(applicationId, "ORDER-1");
    }

    @Test
    void highContractValueWaitsForTheManager() {
        ProcessInstance leasing = startLeasing(5000);
        execute(job("startEvent_leasingRequestReceived", leasing));

        assertThat(leasing).isWaitingAt("userTask_approveApplication");

        leasingProcess.approveApplication(applicationId);
        execute(job("userTask_approveApplication", leasing));
        leasingProcess.prepareContract(applicationId);
        execute(job("userTask_prepareContract", leasing));
        execute(job("serviceTask_orderBike", leasing));
        execute(job("serviceTask_handOver", leasing));

        assertThat(leasing).isEnded()
                .hasPassedInOrder(
                        "startEvent_leasingRequestReceived",
                        "gateway_contractValue",
                        "userTask_approveApplication",
                        "gateway_approvalMerge",
                        "userTask_prepareContract",
                        "serviceTask_orderBike",
                        "serviceTask_handOver",
                        "endEvent_leasingActive")
                .hasNotPassed("serviceTask_autoApprove", "serviceTask_sendReminder");
        verifyNoInteractions(autoApproveApplicationUseCase);
        verify(handOverBikeUseCase).handOver(applicationId, "ORDER-1");
    }

    @Test
    void silentManagerIsRemindedAfterThreeDays() {
        ProcessInstance leasing = startLeasing(5000);
        execute(job("startEvent_leasingRequestReceived", leasing));

        execute(job("timerEvent_reminder", leasing));
        execute(job("serviceTask_sendReminder", leasing));

        assertThat(leasing)
                .hasPassedInOrder("timerEvent_reminder", "serviceTask_sendReminder", "endEvent_reminderSent")
                .isWaitingAt("userTask_approveApplication");
        verify(sendApprovalReminderUseCase).sendReminder(applicationId);
    }

    private ProcessInstance startLeasing(double contractValue) {
        leasingProcess.startLeasing(applicationId, contractValue);
        return processInstanceQuery().processInstanceBusinessKey(applicationId).singleResult();
    }
}
