package io.miragon.miravelo.leasing;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static io.camunda.process.test.api.CamundaAssert.assertThat;
import static io.camunda.process.test.api.assertions.ProcessInstanceSelectors.byProcessId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.camunda.client.CamundaClient;
import io.camunda.client.api.response.ProcessInstanceEvent;
import io.camunda.client.api.search.response.Variable;
import io.camunda.process.test.api.CamundaSpringProcessTest;
import io.miragon.miravelo.leasing.process.BikeLeasingProcessApi;
import io.miragon.miravelo.leasing.process.BikeLeasingProcessApi.FlowNodes;
import io.miragon.miravelo.leasing.process.CreditCheckProcessApi;
import io.miragon.miravelo.leasing.process.ProcessVariables;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;

/**
 * Every result end event of {@code bikeLeasing} and of the child {@code creditCheck}, run on Camunda in a container.
 * The own job workers run for real in this application. The REST tasks run in the connectors container that Camunda
 * Process Test starts next to Camunda, against a WireMock stub of the credit check service on the host, and every
 * request and response is checked against the service's spec.
 */
@SpringBootTest(properties = "camunda.process-test.connectors-enabled=true")
@CamundaSpringProcessTest
@ContextConfiguration(initializers = CreditCheckService.class)
class BikeLeasingProcessTest {

    private static final String APPLICATION_ID = "APP-4711";
    private static final String CUSTOMER_ID = "C-0815";
    private static final String BIKE_ID = "GRAVEL-ONE";
    private static final double MONTHLY_RATE = 89.0;

    @Autowired
    private CamundaClient client;

    @AfterEach
    void everyCallMatchesTheSpec() {
        try {
            assertThat(CreditCheckService.specViolations())
                    .as("requests and responses outside the spec of the credit check service")
                    .isEmpty();
        } finally {
            CreditCheckService.reset();
        }
    }

    @Test
    void aSolventCustomerGetsTheContract() {
        creditScoreIs(700);
        decisionIsRecorded();

        final ProcessInstanceEvent leasing = startLeasing();

        assertThat(leasing)
                .isCompleted()
                .hasCompletedElementsInOrder(
                        FlowNodes.ServiceTaskValidateApplication.ELEMENT_ID,
                        FlowNodes.CallActivityCheckCredit.ELEMENT_ID,
                        FlowNodes.ServiceTaskSendContract.ELEMENT_ID,
                        FlowNodes.EndEventLeasingContracted.ELEMENT_ID)
                .hasVariable(ProcessVariables.CONTRACT_ID, "LC-" + APPLICATION_ID)
                .hasVariable(ProcessVariables.REJECTION_REASON, null);
        assertThat(byProcessId(CreditCheckProcessApi.PROCESS_ID.getValue()))
                .hasCompletedElementsInOrder(
                        CreditCheckProcessApi.FlowNodes.ServiceTaskGetCreditScore.ELEMENT_ID,
                        CreditCheckProcessApi.FlowNodes.ServiceTaskReportDecision.ELEMENT_ID,
                        CreditCheckProcessApi.FlowNodes.EndEventCustomerCreditworthy.ELEMENT_ID);
        assertThat(CreditCheckService.requests())
                .anySatisfy(request -> assertThat(request.getBodyAsString())
                        .contains("\"customerId\":\"" + CUSTOMER_ID + "\"")
                        .contains("\"decision\":\"APPROVED\""))
                .allSatisfy(request ->
                        assertThat(request.getHeader("Authorization")).isEqualTo("Bearer " + CreditCheckService.TOKEN));
    }

    @Test
    void theCallActivityPassesOnlyTheSignature() {
        creditScoreIs(700);
        decisionIsRecorded();

        final ProcessInstanceEvent leasing = startLeasing();
        assertThat(leasing).isCompleted();

        final long child = childInstanceKey(leasing.getProcessInstanceKey());
        // The child sees its declared inputs and what it writes itself, nothing of the parent.
        assertThat(variableNames(child, ProcessVariables.CUSTOMER_ID, ProcessVariables.MONTHLY_RATE, "creditScore"))
                .doesNotContain(ProcessVariables.APPLICATION_ID, ProcessVariables.BIKE_ID);
        // The parent gets the declared outputs back, not the child's internal score.
        assertThat(variableNames(
                        leasing.getProcessInstanceKey(),
                        ProcessVariables.SOLVENT,
                        ProcessVariables.REJECTION_REASON,
                        ProcessVariables.CONTRACT_ID))
                .doesNotContain("creditScore");
    }

    @Test
    void aCustomerWithTooLowAScoreIsRejected() {
        creditScoreIs(420);

        final ProcessInstanceEvent leasing = startLeasing();

        assertThat(leasing)
                .isCompleted()
                .hasCompletedElements(
                        FlowNodes.SendTaskSendRejection.ELEMENT_ID, FlowNodes.EndEventApplicationRejected.ELEMENT_ID)
                .hasNotActivatedElements(FlowNodes.ServiceTaskSendContract.ELEMENT_ID)
                .hasVariable(ProcessVariables.CONTRACT_ID, null)
                .hasVariable(ProcessVariables.REJECTION_REASON, "credit score too low for the monthly rate");
        assertThat(byProcessId(CreditCheckProcessApi.PROCESS_ID.getValue()))
                .hasCompletedElements(CreditCheckProcessApi.FlowNodes.EndEventCustomerNotCreditworthy.ELEMENT_ID)
                .hasNotActivatedElements(CreditCheckProcessApi.FlowNodes.ServiceTaskReportDecision.ELEMENT_ID);
    }

    @Test
    void aCustomerTheServiceDoesNotKnowIsRejected() {
        CreditCheckService.stub(get(urlPathEqualTo("/scores/" + CUSTOMER_ID))
                .willReturn(json(404, """
                        {"code": "CUSTOMER_UNKNOWN", "message": "No customer C-0815"}""")));

        final ProcessInstanceEvent leasing = startLeasing();

        assertThat(leasing)
                .isCompleted()
                .hasCompletedElements(FlowNodes.EndEventApplicationRejected.ELEMENT_ID)
                .hasVariable(ProcessVariables.REJECTION_REASON, "customer unknown to the credit check service");
        assertThat(byProcessId(CreditCheckProcessApi.PROCESS_ID.getValue()))
                .hasCompletedElements(
                        CreditCheckProcessApi.FlowNodes.EventCustomerUnknown.ELEMENT_ID,
                        CreditCheckProcessApi.FlowNodes.EndEventCustomerUnknown.ELEMENT_ID);
    }

    @Test
    void aDecisionTheServiceDoesNotRecordRejectsTheApplication() {
        creditScoreIs(700);
        CreditCheckService.stub(post(urlPathEqualTo("/decisions"))
                .willReturn(json(404, """
                        {"code": "CUSTOMER_UNKNOWN", "message": "No customer C-0815"}""")));

        final ProcessInstanceEvent leasing = startLeasing();

        assertThat(leasing)
                .isCompleted()
                .hasCompletedElements(FlowNodes.EndEventApplicationRejected.ELEMENT_ID)
                .hasNotActivatedElements(FlowNodes.ServiceTaskSendContract.ELEMENT_ID)
                .hasVariable(
                        ProcessVariables.REJECTION_REASON, "credit decision not reported to the credit check service");
        assertThat(byProcessId(CreditCheckProcessApi.PROCESS_ID.getValue()))
                .hasCompletedElements(
                        CreditCheckProcessApi.FlowNodes.EventCustomerUnknownAtReport.ELEMENT_ID,
                        CreditCheckProcessApi.FlowNodes.EndEventDecisionNotReported.ELEMENT_ID);
    }

    private ProcessInstanceEvent startLeasing() {
        final Map<String, Object> variables = new HashMap<>();
        variables.put(ProcessVariables.APPLICATION_ID, APPLICATION_ID);
        variables.put(ProcessVariables.CUSTOMER_ID, CUSTOMER_ID);
        variables.put(ProcessVariables.BIKE_ID, BIKE_ID);
        variables.put(ProcessVariables.MONTHLY_RATE, MONTHLY_RATE);
        return client.newCreateInstanceCommand()
                .bpmnProcessId(BikeLeasingProcessApi.PROCESS_ID.getValue())
                .latestVersion()
                .variables(variables)
                .send()
                .join();
    }

    private static void creditScoreIs(final int score) {
        CreditCheckService.stub(get(urlPathEqualTo("/scores/" + CUSTOMER_ID))
                .willReturn(json(200, """
                        {"customerId": "%s", "score": %d, "rating": "B"}""".formatted(CUSTOMER_ID, score))));
    }

    private static void decisionIsRecorded() {
        CreditCheckService.stub(post(urlPathEqualTo("/decisions"))
                .willReturn(json(201, """
                        {"decisionId": "DEC-1", "receivedAt": "2027-01-15T10:00:00Z"}""")));
    }

    private static com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder json(
            final int status, final String body) {
        return aResponse().withStatus(status).withHeader("Content-Type", "application/json").withBody(body);
    }

    private long childInstanceKey(final long parentKey) {
        return await().atMost(Duration.ofSeconds(30))
                .until(
                        () -> client.newProcessInstanceSearchRequest()
                                .filter(filter -> filter.parentProcessInstanceKey(parentKey))
                                .send()
                                .join()
                                .items(),
                        items -> !items.isEmpty())
                .getFirst()
                .getProcessInstanceKey();
    }

    /**
     * The variables of the instance itself (its root scope, not the local variables of its tasks), once the search
     * shows the expected ones.
     */
    private List<String> variableNames(final long processInstanceKey, final String... expected) {
        return await().atMost(Duration.ofSeconds(30))
                .until(
                        () -> client.newVariableSearchRequest()
                                .filter(filter -> filter.processInstanceKey(processInstanceKey))
                                .send()
                                .join()
                                .items()
                                .stream()
                                .filter(variable -> variable.getScopeKey() == processInstanceKey)
                                .map(Variable::getName)
                                .toList(),
                        names -> names.containsAll(List.of(expected)));
    }
}
