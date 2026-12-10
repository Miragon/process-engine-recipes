package io.miragon.miravelo.damage.adapter.process;

import io.camunda.client.CamundaClient;
import io.camunda.client.api.response.ProcessInstanceEvent;
import io.miragon.miravelo.damage.adapter.process.DamageReportWorkerProcessApi.FlowNodes;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

import static io.camunda.process.test.api.CamundaAssert.assertThat;

/**
 * Runs the worker route with {@code FakeDamageTriage}, the triage of the profile {@code fake}: the process is tested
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
                .hasCompletedElementsInOrder(FlowNodes.ServiceTaskLookUpContract.ELEMENT_ID, FlowNodes.ServiceTaskTriageDamage.ELEMENT_ID,
                        FlowNodes.ServiceTaskBookRepair.ELEMENT_ID, FlowNodes.EndEventDamageReportHandled.ELEMENT_ID)
                .hasNotActivatedElements(FlowNodes.ServiceTaskOrderReplacementBike.ELEMENT_ID, FlowNodes.UserTaskAssessDamage.ELEMENT_ID)
                .hasVariable("nextStep", "REPAIR")
                .hasVariable(ProcessVariables.REPAIR_ORDER_ID, "REPAIR-C-4711");
    }

    @Test
    void damagedFrameGetsAReplacementBike() {
        var damageReport = startDamageReport("The frame is cracked.");

        assertThat(damageReport).isCompleted()
                .hasCompletedElements(FlowNodes.ServiceTaskOrderReplacementBike.ELEMENT_ID)
                .hasNotActivatedElements(FlowNodes.ServiceTaskBookRepair.ELEMENT_ID, FlowNodes.UserTaskAssessDamage.ELEMENT_ID)
                .hasVariable(ProcessVariables.REPLACEMENT_ORDER_ID, "REPLACEMENT-C-4711");
    }

    @Test
    void unclearReportGoesToTheServiceTeam() {
        var damageReport = startDamageReport("Please call me back.");

        assertThat(damageReport).isActive()
                .hasActiveElements(FlowNodes.UserTaskAssessDamage.ELEMENT_ID)
                .hasNotActivatedElements(FlowNodes.ServiceTaskBookRepair.ELEMENT_ID, FlowNodes.ServiceTaskOrderReplacementBike.ELEMENT_ID)
                .hasVariable("nextStep", "SERVICE_TEAM");
    }

    private ProcessInstanceEvent startDamageReport(String report) {
        return client.newCreateInstanceCommand()
                .bpmnProcessId(DamageReportWorkerProcessApi.PROCESS_ID.getValue())
                .latestVersion()
                .variables(Map.of("contractId", "C-4711", "damageReport", report))
                .send()
                .join();
    }
}
