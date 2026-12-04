package io.miragon.miravelo.damage.adapter.process;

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
 * Runs the delegate route with {@code FakeNextStepAdvisor}, the advisor of the default profile: the process is tested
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
                .hasPassedInOrder("serviceTask_lookUpContract", "serviceTask_chooseNextStep", "serviceTask_bookRepair",
                        "endEvent_damageReportHandled")
                .hasNotPassed("serviceTask_orderReplacementBike", "userTask_assessDamage");
        assertThat(variable(damageReport, "nextStep")).isEqualTo("BOOK_REPAIR");
        assertThat(variable(damageReport, "repairOrderId")).isEqualTo("REPAIR-C-4711");
    }

    @Test
    void damagedFrameGetsAReplacementBike() {
        var damageReport = startDamageReport("The frame is cracked.");
        ProcessJobs.runUntilIdle(managementService, damageReport);

        assertThat(damageReport).isEnded()
                .hasPassed("serviceTask_orderReplacementBike")
                .hasNotPassed("serviceTask_bookRepair", "userTask_assessDamage");
        assertThat(variable(damageReport, "replacementOrderId")).isEqualTo("REPLACEMENT-C-4711");
    }

    @Test
    void unclearReportGoesToTheServiceTeam() {
        var damageReport = startDamageReport("Please call me back.");
        ProcessJobs.runUntilIdle(managementService, damageReport);

        assertThat(damageReport).isWaitingAt("userTask_assessDamage")
                .hasNotPassed("serviceTask_bookRepair", "serviceTask_orderReplacementBike");
        assertThat(variable(damageReport, "nextStep")).isEqualTo("ASK_SERVICE_TEAM");
    }

    private ProcessInstance startDamageReport(String report) {
        return runtimeService.startProcessInstanceByKey("damageReportDelegate",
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
