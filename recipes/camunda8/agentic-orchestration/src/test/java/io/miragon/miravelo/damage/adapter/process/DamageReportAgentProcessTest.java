package io.miragon.miravelo.damage.adapter.process;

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
                toolCall("serviceTask_lookUpContract", "{}"),
                toolCall("serviceTask_bookRepair", "{\"damageSummary\": \"The rear brake is broken.\"}"),
                text("{\"handled\": true, \"summary\": \"Repair REPAIR-C-4711 is booked for the broken rear brake.\"}"));

        var damageReport = startDamageReport("The rear brake is broken.");

        assertThat(damageReport).isCompleted()
                .hasCompletedElementsInOrder("serviceTask_lookUpContract", "serviceTask_bookRepair", "endEvent_damageReportHandled")
                .hasNotActivatedElements("serviceTask_orderReplacementBike", "userTask_assessDamage", "userTask_reviewAgentResult")
                .hasVariable("repairOrderId", "REPAIR-C-4711");
        assertThat(FakeLlm.requestBodies().getFirst())
                .contains("Handle the damage report for leasing contract C-4711.")
                .contains("<report>The rear brake is broken.</report>");
        assertThat(FakeLlm.requestBodies().getLast()).contains("REPAIR-C-4711");
    }

    @Test
    void agentWaitsForTheServiceTeamAndFollowsItsAnswer() {
        FakeLlm.answersInOrder(
                toolCall("serviceTask_lookUpContract", "{}"),
                toolCall("userTask_assessDamage", "{\"question\": \"Can the bent frame be repaired?\"}"),
                toolCall("serviceTask_orderReplacementBike", "{}"),
                text("{\"handled\": true, \"summary\": \"Replacement bike REPLACEMENT-C-4711 is ordered, as the service team decided.\"}"));

        var damageReport = startDamageReport("I crashed, the frame is bent.");

        assertThat(damageReport).isActive().hasActiveElements("userTask_assessDamage");
        processTestContext.completeUserTask(byElementId("userTask_assessDamage"),
                Map.of("assessment", "No, the frame is cracked. Order a replacement bike."));

        assertThat(damageReport).isCompleted()
                .hasCompletedElementsInOrder("serviceTask_lookUpContract", "userTask_assessDamage", "serviceTask_orderReplacementBike",
                        "endEvent_damageReportHandled")
                .hasNotActivatedElements("serviceTask_bookRepair", "userTask_reviewAgentResult")
                .hasVariable("replacementOrderId", "REPLACEMENT-C-4711");
        assertThat(FakeLlm.requestBodies().get(2))
                .contains("Can the bent frame be repaired?")
                .contains("No, the frame is cracked. Order a replacement bike.");
    }

    @Test
    void agentThatCannotHandleTheCaseHandsItToAPerson() {
        FakeLlm.answersInOrder(
                toolCall("serviceTask_lookUpContract", "{}"),
                text("{\"handled\": false, \"summary\": \"The report does not say what is damaged.\"}"));

        var damageReport = startDamageReport("Please call me back.");

        assertThat(damageReport).isActive()
                .hasActiveElements("userTask_reviewAgentResult")
                .hasNotActivatedElements("serviceTask_bookRepair", "serviceTask_orderReplacementBike", "userTask_assessDamage");
    }

    @Test
    void agentThatClaimsWorkItDidNotDoHandsTheCaseToAPerson() {
        FakeLlm.answersInOrder(
                toolCall("serviceTask_lookUpContract", "{}"),
                text("{\"handled\": true, \"summary\": \"Repair booked.\"}"));

        var damageReport = startDamageReport("The rear brake is broken.");

        assertThat(damageReport).isActive()
                .hasActiveElements("userTask_reviewAgentResult")
                .hasNotActivatedElements("serviceTask_bookRepair", "serviceTask_orderReplacementBike");
    }

    @Test
    void answerThatIsNoJsonHandsTheCaseToAPerson() {
        FakeLlm.answersInOrder(
                toolCall("serviceTask_lookUpContract", "{}"),
                toolCall("serviceTask_bookRepair", "{\"damageSummary\": \"The rear brake is broken.\"}"),
                text("I booked the repair."));

        var damageReport = startDamageReport("The rear brake is broken.");

        assertThat(damageReport).isActive()
                .hasCompletedElements("serviceTask_bookRepair")
                .hasActiveElements("userTask_reviewAgentResult");
    }

    @Test
    void agentThatReachesItsLimitHandsTheCaseToAPerson() {
        FakeLlm.answersInOrder(Collections.nCopies(10, toolCall("serviceTask_lookUpContract", "{}")).toArray(FakeLlm.Answer[]::new));

        var damageReport = startDamageReport("The rear brake is broken.");

        assertThat(damageReport).isActive()
                .hasCompletedElements("event_agentLimitReached")
                .hasActiveElements("userTask_reviewAgentResult");
        assertThat(FakeLlm.requestBodies()).hasSize(10);
    }

    private ProcessInstanceEvent startDamageReport(String report) {
        return client.newCreateInstanceCommand()
                .bpmnProcessId("damageReportAgent")
                .latestVersion()
                .variables(Map.of("contractId", "C-4711", "damageReport", report))
                .send()
                .join();
    }
}
