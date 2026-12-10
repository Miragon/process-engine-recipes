package io.miragon.miravelo.damage.adapter.process;

import io.miragon.miravelo.damage.adapter.process.DamageReportAgentProcessApi.FlowNodes;
import org.cibseven.bpm.engine.HistoryService;
import org.cibseven.bpm.engine.ManagementService;
import org.cibseven.bpm.engine.ProcessEngine;
import org.cibseven.bpm.engine.RuntimeService;
import org.cibseven.bpm.engine.TaskService;
import org.cibseven.bpm.engine.runtime.ProcessInstance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

import static io.miragon.miravelo.damage.adapter.process.FakeLlm.text;
import static io.miragon.miravelo.damage.adapter.process.FakeLlm.toolCall;
import static org.assertj.core.api.Assertions.assertThat;
import static org.cibseven.bpm.engine.test.assertions.bpmn.BpmnAwareTests.assertThat;
import static org.cibseven.bpm.engine.test.assertions.bpmn.BpmnAwareTests.complete;
import static org.cibseven.bpm.engine.test.assertions.bpmn.BpmnAwareTests.init;
import static org.cibseven.bpm.engine.test.assertions.bpmn.BpmnAwareTests.task;
import static org.cibseven.bpm.engine.test.assertions.bpmn.BpmnAwareTests.withVariables;

@ProcessTest
class DamageReportAgentProcessTest {

    @Autowired
    private ProcessEngine processEngine;

    @Autowired
    private RuntimeService runtimeService;

    @Autowired
    private TaskService taskService;

    @Autowired
    private HistoryService historyService;

    @Autowired
    private ManagementService managementService;

    @BeforeEach
    void setUp() {
        init(processEngine);
    }

    @Test
    void agentBooksRepairAndCompletes() {
        FakeLlm.answersInOrder(
                toolCall(FlowNodes.ServiceTaskLookUpContract.ELEMENT_ID, "{}"),
                toolCall(FlowNodes.ServiceTaskBookRepair.ELEMENT_ID, "{\"damageSummary\": \"The rear brake is broken.\"}"),
                toolCall("completeScope", "{}"),
                text("Repair REPAIR-C-4711 is booked for the broken rear brake."));

        var damageReport = startDamageReport("The rear brake is broken.");
        ProcessJobs.runUntilIdle(managementService, damageReport);

        assertThat(damageReport).isEnded()
                .hasPassedInOrder(FlowNodes.ServiceTaskLookUpContract.ELEMENT_ID, FlowNodes.ServiceTaskBookRepair.ELEMENT_ID,
                        FlowNodes.EndEventDamageReportHandled.ELEMENT_ID)
                .hasNotPassed(FlowNodes.ServiceTaskOrderReplacementBike.ELEMENT_ID, FlowNodes.UserTaskAssessDamage.ELEMENT_ID,
                        FlowNodes.UserTaskReviewAgentResult.ELEMENT_ID);
        assertThat(variable(damageReport, "repairOrderId")).isEqualTo("REPAIR-C-4711");
        assertThat(variable(damageReport, "agentOutput_outcome")).isEqualTo("completed");
        assertThat(variable(damageReport, "agentOutput")).isEqualTo("Repair REPAIR-C-4711 is booked for the broken rear brake.");
        assertThat(FakeLlm.requestBodies().getFirst())
                .contains("Handle the damage report for leasing contract C-4711.")
                .contains("\\\"processData\\\":{\\\"damageReport\\\":\\\"The rear brake is broken.\\\"}");
    }

    @Test
    void agentWaitsForTheServiceTeamAndFollowsItsAnswer() {
        FakeLlm.answersInOrder(
                toolCall(FlowNodes.ServiceTaskLookUpContract.ELEMENT_ID, "{}"),
                toolCall(FlowNodes.UserTaskAssessDamage.ELEMENT_ID, "{\"question\": \"Can the bent frame be repaired?\"}"),
                text("Waiting for the service team."),
                toolCall(FlowNodes.ServiceTaskOrderReplacementBike.ELEMENT_ID, "{}"),
                toolCall("completeScope", "{}"),
                text("Replacement bike REPLACEMENT-C-4711 is ordered, as the service team decided."));

        var damageReport = startDamageReport("I crashed, the frame is bent.");
        ProcessJobs.runUntilIdle(managementService, damageReport);

        assertThat(damageReport).isWaitingAt(FlowNodes.UserTaskAssessDamage.ELEMENT_ID);
        assertThat(runtimeService.getVariable(damageReport.getId(), "agentOutput_outcome")).isEqualTo("waiting");
        assertThat(taskService.getVariable(task(damageReport).getId(), ProcessVariables.QUESTION)).isEqualTo("Can the bent frame be repaired?");

        complete(task(damageReport), withVariables("assessment", "No, the frame is cracked. Order a replacement bike."));
        ProcessJobs.runUntilIdle(managementService, damageReport);

        assertThat(damageReport).isEnded()
                .hasPassedInOrder(FlowNodes.ServiceTaskLookUpContract.ELEMENT_ID, FlowNodes.UserTaskAssessDamage.ELEMENT_ID,
                        FlowNodes.ServiceTaskOrderReplacementBike.ELEMENT_ID, FlowNodes.EndEventDamageReportHandled.ELEMENT_ID)
                .hasNotPassed(FlowNodes.ServiceTaskBookRepair.ELEMENT_ID, FlowNodes.UserTaskReviewAgentResult.ELEMENT_ID);
        assertThat(variable(damageReport, "replacementOrderId")).isEqualTo("REPLACEMENT-C-4711");
        assertThat(FakeLlm.requestBodies().get(3)).contains("No, the frame is cracked. Order a replacement bike.");
    }

    @Test
    void agentThatStopsWithoutCompletingHandsTheCaseToAPerson() {
        FakeLlm.answersInOrder(
                toolCall(FlowNodes.ServiceTaskLookUpContract.ELEMENT_ID, "{}"),
                text("The report does not say what is damaged."));

        var damageReport = startDamageReport("Please call me back.");
        ProcessJobs.runUntilIdle(managementService, damageReport);

        assertThat(damageReport).isWaitingAt(FlowNodes.UserTaskReviewAgentResult.ELEMENT_ID)
                .hasNotPassed(FlowNodes.ServiceTaskBookRepair.ELEMENT_ID, FlowNodes.ServiceTaskOrderReplacementBike.ELEMENT_ID,
                        FlowNodes.UserTaskAssessDamage.ELEMENT_ID);
        assertThat(runtimeService.getVariable(damageReport.getId(), "agentOutput_outcome")).isEqualTo("ended");
        assertThat(runtimeService.getVariable(damageReport.getId(), "agentOutput")).isEqualTo("The report does not say what is damaged.");
    }

    @Test
    void agentThatCompletesWithoutBookingHandsTheCaseToAPerson() {
        FakeLlm.answersInOrder(
                toolCall(FlowNodes.ServiceTaskLookUpContract.ELEMENT_ID, "{}"),
                toolCall("completeScope", "{}"),
                text("Repair booked."));

        var damageReport = startDamageReport("The rear brake is broken.");
        ProcessJobs.runUntilIdle(managementService, damageReport);

        assertThat(damageReport).isWaitingAt(FlowNodes.UserTaskReviewAgentResult.ELEMENT_ID)
                .hasNotPassed(FlowNodes.ServiceTaskBookRepair.ELEMENT_ID, FlowNodes.ServiceTaskOrderReplacementBike.ELEMENT_ID);
        assertThat(runtimeService.getVariable(damageReport.getId(), "agentOutput_outcome")).isEqualTo("completed");
    }

    private ProcessInstance startDamageReport(String report) {
        return runtimeService.startProcessInstanceByKey(DamageReportAgentProcessApi.PROCESS_ID.getValue(),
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
