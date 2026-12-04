package io.miragon.miravelo.damage.adapter.process;

import io.camunda.client.CamundaClient;
import io.camunda.client.api.response.ProcessInstanceEvent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

import static io.camunda.process.test.api.CamundaAssert.assertThat;

/**
 * Runs the worker route with {@code FakeNextStepAdvisor}, the advisor of the default profile: the process is tested
 * without a model. The LLM adapters have tests of their own.
 */
@ProcessTest
class DamageReportWorkerProcessTest {

    @Autowired
    private CamundaClient client;

    @Test
    void repairablePartIsRepaired() {
        var damageReport = startDamageReport("The rear brake is broken.");

        assertThat(damageReport).isCompleted()
                .hasCompletedElementsInOrder("serviceTask_lookUpContract", "serviceTask_chooseNextStep",
                        "serviceTask_bookRepair", "endEvent_damageReportHandled")
                .hasNotActivatedElements("serviceTask_orderReplacementBike", "userTask_assessDamage")
                .hasVariable("nextStep", "BOOK_REPAIR")
                .hasVariable("repairOrderId", "REPAIR-C-4711");
    }

    @Test
    void damagedFrameGetsAReplacementBike() {
        var damageReport = startDamageReport("The frame is cracked.");

        assertThat(damageReport).isCompleted()
                .hasCompletedElements("serviceTask_orderReplacementBike")
                .hasNotActivatedElements("serviceTask_bookRepair", "userTask_assessDamage")
                .hasVariable("replacementOrderId", "REPLACEMENT-C-4711");
    }

    @Test
    void unclearReportGoesToTheServiceTeam() {
        var damageReport = startDamageReport("Please call me back.");

        assertThat(damageReport).isActive()
                .hasActiveElements("userTask_assessDamage")
                .hasNotActivatedElements("serviceTask_bookRepair", "serviceTask_orderReplacementBike")
                .hasVariable("nextStep", "ASK_SERVICE_TEAM");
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
