package io.miragon.miravelo.damage.adapter.process;

import io.miragon.miravelo.damage.adapter.process.DamageReportDelegateProcessApi.FlowNodes;
import org.cibseven.bpm.engine.HistoryService;
import org.cibseven.bpm.engine.ManagementService;
import org.cibseven.bpm.engine.ProcessEngine;
import org.cibseven.bpm.engine.RuntimeService;
import org.cibseven.bpm.engine.runtime.ProcessInstance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.cibseven.bpm.engine.test.assertions.bpmn.BpmnAwareTests.assertThat;
import static org.cibseven.bpm.engine.test.assertions.bpmn.BpmnAwareTests.init;

/**
 * Runs the delegate route with {@code FakeDamageTriage}, the triage of the profile {@code fake}: the process is tested
 * without a model. The LLM adapters have tests of their own.
 */
@ProcessTest
class DamageReportDelegateProcessTest {

    @Autowired
    private ProcessEngine processEngine;

    @Autowired
    private RuntimeService runtimeService;

    @Autowired
    private HistoryService historyService;

    @Autowired
    private ManagementService managementService;

    @BeforeEach
    void setUp() {
        init(processEngine);
    }

    @Test
    void repairablePartIsRepaired() {
        var damageReport = startDamageReport("The rear brake is broken.");
        ProcessJobs.runUntilIdle(managementService, damageReport);

        assertThat(damageReport).isEnded()
                .hasPassedInOrder(FlowNodes.ServiceTaskLookUpContract.ELEMENT_ID, FlowNodes.ServiceTaskTriageDamage.ELEMENT_ID,
                        FlowNodes.ServiceTaskBookRepair.ELEMENT_ID, FlowNodes.EndEventDamageReportHandled.ELEMENT_ID)
                .hasNotPassed(FlowNodes.ServiceTaskOrderReplacementBike.ELEMENT_ID, FlowNodes.UserTaskAssessDamage.ELEMENT_ID);
        assertThat(variable(damageReport, "nextStep")).isEqualTo("REPAIR");
        assertThat(variable(damageReport, "repairOrderId")).isEqualTo("REPAIR-C-4711");
    }

    @Test
    void damagedFrameGetsAReplacementBike() {
        var damageReport = startDamageReport("The frame is cracked.");
        ProcessJobs.runUntilIdle(managementService, damageReport);

        assertThat(damageReport).isEnded()
                .hasPassed(FlowNodes.ServiceTaskOrderReplacementBike.ELEMENT_ID)
                .hasNotPassed(FlowNodes.ServiceTaskBookRepair.ELEMENT_ID, FlowNodes.UserTaskAssessDamage.ELEMENT_ID);
        assertThat(variable(damageReport, "replacementOrderId")).isEqualTo("REPLACEMENT-C-4711");
    }

    @Test
    void unclearReportGoesToTheServiceTeam() {
        var damageReport = startDamageReport("Please call me back.");
        ProcessJobs.runUntilIdle(managementService, damageReport);

        assertThat(damageReport).isWaitingAt(FlowNodes.UserTaskAssessDamage.ELEMENT_ID)
                .hasNotPassed(FlowNodes.ServiceTaskBookRepair.ELEMENT_ID, FlowNodes.ServiceTaskOrderReplacementBike.ELEMENT_ID);
        assertThat(variable(damageReport, "nextStep")).isEqualTo("SERVICE_TEAM");
    }

    private ProcessInstance startDamageReport(String report) {
        return runtimeService.startProcessInstanceByKey(DamageReportDelegateProcessApi.PROCESS_ID.getValue(),
                Map.of("contractId", "C-4711", "damageReport", report));
    }

    private Object variable(ProcessInstance processInstance, String name) {
        return historyService.createHistoricVariableInstanceQuery()
                .processInstanceId(processInstance.getId())
                .variableName(name)
                .singleResult()
                .getValue();
    }
}
