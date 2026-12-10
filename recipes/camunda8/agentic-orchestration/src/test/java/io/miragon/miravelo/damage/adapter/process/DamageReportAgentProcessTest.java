package io.miragon.miravelo.damage.adapter.process;

import io.miragon.miravelo.damage.adapter.process.DamageReportAgentProcessApi.FlowNodes;
import io.camunda.client.CamundaClient;
import io.camunda.client.api.response.ProcessInstanceEvent;
import io.camunda.process.test.api.CamundaProcessTestContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Collections;
import java.util.Map;

import static io.camunda.process.test.api.CamundaAssert.assertThat;
import static io.camunda.process.test.api.assertions.UserTaskSelectors.byElementId;
import static io.miragon.miravelo.damage.adapter.process.FakeLlm.text;
import static io.miragon.miravelo.damage.adapter.process.FakeLlm.toolCall;
import static org.assertj.core.api.Assertions.assertThat;

@ProcessTest
class DamageReportAgentProcessTest {

    @Autowired
    private CamundaClient client;

    @Autowired
    private CamundaProcessTestContext processTestContext;

    @Test
    void agentBooksRepairAndHandlesTheCase() {
        FakeLlm.answersInOrder(
                toolCall(FlowNodes.ServiceTaskLookUpContract.ELEMENT_ID, "{}"),
                toolCall(FlowNodes.ServiceTaskBookRepair.ELEMENT_ID, "{\"damageSummary\": \"The rear brake is broken.\"}"),
                text("{\"handled\": true, \"summary\": \"Repair REPAIR-C-4711 is booked for the broken rear brake.\"}"));

        var damageReport = startDamageReport("The rear brake is broken.");

        assertThat(damageReport).isCompleted()
                .hasCompletedElementsInOrder(FlowNodes.ServiceTaskLookUpContract.ELEMENT_ID, FlowNodes.ServiceTaskBookRepair.ELEMENT_ID,
                        FlowNodes.EndEventDamageReportHandled.ELEMENT_ID)
                .hasNotActivatedElements(FlowNodes.ServiceTaskOrderReplacementBike.ELEMENT_ID,
                        FlowNodes.UserTaskAssessDamage.ELEMENT_ID, FlowNodes.UserTaskReviewAgentResult.ELEMENT_ID)
                .hasVariable(ProcessVariables.REPAIR_ORDER_ID, "REPAIR-C-4711");
        assertThat(FakeLlm.requestBodies().getFirst())
                .contains("Handle the damage report for leasing contract C-4711.")
                .contains("<report>The rear brake is broken.</report>");
        assertThat(FakeLlm.requestBodies().getLast()).contains("REPAIR-C-4711");
    }

    @Test
    void agentWaitsForTheServiceTeamAndFollowsItsAnswer() {
        FakeLlm.answersInOrder(
                toolCall(FlowNodes.ServiceTaskLookUpContract.ELEMENT_ID, "{}"),
                toolCall(FlowNodes.UserTaskAssessDamage.ELEMENT_ID, "{\"question\": \"Can the bent frame be repaired?\"}"),
                toolCall(FlowNodes.ServiceTaskOrderReplacementBike.ELEMENT_ID, "{}"),
                text("{\"handled\": true, \"summary\": \"Replacement bike REPLACEMENT-C-4711 is ordered, as the service team decided.\"}"));

        var damageReport = startDamageReport("I crashed, the frame is bent.");

        assertThat(damageReport).isActive().hasActiveElements(FlowNodes.UserTaskAssessDamage.ELEMENT_ID);
        processTestContext.completeUserTask(byElementId(FlowNodes.UserTaskAssessDamage.ELEMENT_ID),
                Map.of("assessment", "No, the frame is cracked. Order a replacement bike."));

        assertThat(damageReport).isCompleted()
                .hasCompletedElementsInOrder(FlowNodes.ServiceTaskLookUpContract.ELEMENT_ID, FlowNodes.UserTaskAssessDamage.ELEMENT_ID,
                        FlowNodes.ServiceTaskOrderReplacementBike.ELEMENT_ID,
                        FlowNodes.EndEventDamageReportHandled.ELEMENT_ID)
                .hasNotActivatedElements(FlowNodes.ServiceTaskBookRepair.ELEMENT_ID, FlowNodes.UserTaskReviewAgentResult.ELEMENT_ID)
                .hasVariable(ProcessVariables.REPLACEMENT_ORDER_ID, "REPLACEMENT-C-4711");
        assertThat(FakeLlm.requestBodies().get(2))
                .contains("Can the bent frame be repaired?")
                .contains("No, the frame is cracked. Order a replacement bike.");
    }

    @Test
    void agentThatCannotHandleTheCaseHandsItToAPerson() {
        FakeLlm.answersInOrder(
                toolCall(FlowNodes.ServiceTaskLookUpContract.ELEMENT_ID, "{}"),
                text("{\"handled\": false, \"summary\": \"The report does not say what is damaged.\"}"));

        var damageReport = startDamageReport("Please call me back.");

        assertThat(damageReport).isActive()
                .hasActiveElements(FlowNodes.UserTaskReviewAgentResult.ELEMENT_ID)
                .hasNotActivatedElements(FlowNodes.ServiceTaskBookRepair.ELEMENT_ID,
                        FlowNodes.ServiceTaskOrderReplacementBike.ELEMENT_ID, FlowNodes.UserTaskAssessDamage.ELEMENT_ID);
    }

    @Test
    void agentThatClaimsWorkItDidNotDoHandsTheCaseToAPerson() {
        FakeLlm.answersInOrder(
                toolCall(FlowNodes.ServiceTaskLookUpContract.ELEMENT_ID, "{}"),
                text("{\"handled\": true, \"summary\": \"Repair booked.\"}"));

        var damageReport = startDamageReport("The rear brake is broken.");

        assertThat(damageReport).isActive()
                .hasActiveElements(FlowNodes.UserTaskReviewAgentResult.ELEMENT_ID)
                .hasNotActivatedElements(FlowNodes.ServiceTaskBookRepair.ELEMENT_ID,
                        FlowNodes.ServiceTaskOrderReplacementBike.ELEMENT_ID);
    }

    @Test
    void answerThatIsNoJsonHandsTheCaseToAPerson() {
        FakeLlm.answersInOrder(
                toolCall(FlowNodes.ServiceTaskLookUpContract.ELEMENT_ID, "{}"),
                toolCall(FlowNodes.ServiceTaskBookRepair.ELEMENT_ID, "{\"damageSummary\": \"The rear brake is broken.\"}"),
                text("I booked the repair."));

        var damageReport = startDamageReport("The rear brake is broken.");

        assertThat(damageReport).isActive()
                .hasCompletedElements(FlowNodes.ServiceTaskBookRepair.ELEMENT_ID)
                .hasActiveElements(FlowNodes.UserTaskReviewAgentResult.ELEMENT_ID);
    }

    @Test
    void agentThatReachesItsLimitHandsTheCaseToAPerson() {
        var lookUpContract = toolCall(FlowNodes.ServiceTaskLookUpContract.ELEMENT_ID, "{}");
        FakeLlm.answersInOrder(Collections.nCopies(10, lookUpContract).toArray(FakeLlm.Answer[]::new));

        var damageReport = startDamageReport("The rear brake is broken.");

        assertThat(damageReport).isActive()
                .hasCompletedElements(FlowNodes.EventAgentLimitReached.ELEMENT_ID)
                .hasActiveElements(FlowNodes.UserTaskReviewAgentResult.ELEMENT_ID);
        assertThat(FakeLlm.requestBodies()).hasSize(10);
    }

    private ProcessInstanceEvent startDamageReport(String report) {
        return client.newCreateInstanceCommand()
                .bpmnProcessId(DamageReportAgentProcessApi.PROCESS_ID.getValue())
                .latestVersion()
                .variables(Map.of("contractId", "C-4711", "damageReport", report))
                .send()
                .join();
    }
}
