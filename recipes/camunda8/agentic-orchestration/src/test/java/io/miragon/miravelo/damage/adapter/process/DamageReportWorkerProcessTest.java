package io.miragon.miravelo.damage.adapter.process;

import io.camunda.client.CamundaClient;
import io.camunda.client.api.response.ProcessInstanceEvent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

import static io.camunda.process.test.api.CamundaAssert.assertThat;
import static io.miragon.miravelo.damage.adapter.process.FakeLlm.text;
import static org.assertj.core.api.Assertions.assertThat;

@ProcessTest
class DamageReportWorkerProcessTest {

    @Autowired
    private CamundaClient client;

    @Test
    void modelChoosesRepair() {
        FakeLlm.answersInOrder(
                text("{\"nextStep\": \"BOOK_REPAIR\", \"reason\": \"A broken brake can be repaired and is covered.\"}"));

        var damageReport = startDamageReport("The rear brake is broken.");

        assertThat(damageReport).isCompleted()
                .hasCompletedElementsInOrder("serviceTask_lookUpContract", "serviceTask_chooseNextStep",
                        "serviceTask_bookRepair", "endEvent_damageReportHandled")
                .hasNotActivatedElements("serviceTask_orderReplacementBike", "userTask_assessDamage")
                .hasVariable("repairOrderId", "REPAIR-C-4711")
                .hasVariable("nextStepReason", "A broken brake can be repaired and is covered.");
        assertThat(FakeLlm.requestBodies().getFirst())
                .contains("\"json_schema\"")
                .contains("<report>The rear brake is broken.</report>");
    }

    @Test
    void modelChoosesReplacementBike() {
        FakeLlm.answersInOrder(
                text("{\"nextStep\": \"ORDER_REPLACEMENT_BIKE\", \"reason\": \"A cracked frame cannot be repaired.\"}"));

        var damageReport = startDamageReport("The frame is cracked.");

        assertThat(damageReport).isCompleted()
                .hasCompletedElements("serviceTask_orderReplacementBike")
                .hasNotActivatedElements("serviceTask_bookRepair", "userTask_assessDamage")
                .hasVariable("replacementOrderId", "REPLACEMENT-C-4711");
    }

    @Test
    void modelHandsUnclearReportToTheServiceTeam() {
        FakeLlm.answersInOrder(
                text("{\"nextStep\": \"ASK_SERVICE_TEAM\", \"reason\": \"The report does not say what is damaged.\"}"));

        var damageReport = startDamageReport("Please call me back.");

        assertThat(damageReport).isActive()
                .hasActiveElements("userTask_assessDamage")
                .hasNotActivatedElements("serviceTask_bookRepair", "serviceTask_orderReplacementBike");
    }

    private ProcessInstanceEvent startDamageReport(String report) {
        return client.newCreateInstanceCommand()
                .bpmnProcessId("damageReportWorker")
                .latestVersion()
                .variables(Map.of("contractId", "C-4711", "damageReport", report))
                .send()
                .join();
    }
}
