package io.miragon.miravelo.leasing.process;

import static io.camunda.process.test.api.CamundaAssert.assertThat;
import static io.camunda.process.test.api.CamundaAssert.assertThatUserTask;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.camunda.client.CamundaClient;
import io.camunda.client.api.response.ProcessInstanceEvent;
import io.camunda.process.test.api.CamundaProcessTestContext;
import io.camunda.process.test.api.CamundaSpringProcessTest;
import io.camunda.process.test.api.assertions.UserTaskSelectors;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormDefinition;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormSubmission;
import io.miragon.miravelo.formsbackendvalidation.runtime.validation.FormSubmissionValidator;
import io.miragon.miravelo.leasing.adapter.outbound.camunda.ProcessVariables;
import io.miragon.miravelo.leasing.adapter.process.LeasingApplicationProcessApi;
import io.miragon.miravelo.leasing.adapter.process.LeasingApplicationProcessApi.FlowNodes;
import io.miragon.miravelo.leasing.application.port.outbound.LeasingProcessPort;
import io.miragon.miravelo.leasing.application.port.outbound.TaskInboxPort;
import io.miragon.miravelo.leasing.application.port.outbound.TaskInboxPort.OpenTask;
import io.miragon.miravelo.leasing.config.Role;
import io.miragon.miravelo.leasing.domain.ApplicationId;
import io.miragon.miravelo.leasing.domain.ApplicationOutcome;
import io.miragon.miravelo.leasing.domain.ApplicationStatus;
import io.miragon.miravelo.leasing.domain.BikeModel;
import io.miragon.miravelo.leasing.domain.CreditDecision;
import io.miragon.miravelo.leasing.domain.EmployeeId;
import io.miragon.miravelo.leasing.domain.LeaseTerm;
import io.miragon.miravelo.leasing.domain.LeasingApplication;
import io.miragon.miravelo.leasing.domain.MonthlyRate;
import io.miragon.miravelo.leasing.domain.ProcessInstanceKey;
import io.miragon.miravelo.leasing.domain.RejectionReason;
import io.miragon.miravelo.leasing.domain.TaskKey;
import io.miragon.miravelo.leasing.domain.UserName;
import io.miragon.miravelo.leasing.forms.CheckCreditRatingForm;
import io.miragon.miravelo.leasing.forms.CheckCreditRatingSubmission;
import io.miragon.miravelo.leasing.forms.LeasingApplicationForm;
import io.miragon.miravelo.leasing.forms.LeasingApplicationSubmission;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * The process on a real engine in a container, driven with the generated contracts: every submission is built from the
 * generated records, checked by the validator like the backend checks it, then sent. No key or option value is a
 * string literal here: the keys and options come from the form contracts, the process and element ids from the
 * Process API, so a renamed option or element breaks this test at compile time.
 */
@SpringBootTest(
        properties = "camunda.process-test.camunda-env-vars[CAMUNDA_PROCESSINSTANCECREATION_BUSINESSIDUNIQUENESSENABLED]=true")
@CamundaSpringProcessTest
class LeasingApplicationProcessTest {

    private static final String CHECK_CREDIT_RATING = FlowNodes.UserTaskCheckCreditRating.ELEMENT_ID;
    private static final String REASON = "The employer does not take part in bike leasing.";

    private final FormSubmissionValidator validator = new FormSubmissionValidator();

    @Autowired
    private CamundaClient client;

    @Autowired
    private CamundaProcessTestContext processTest;

    @Autowired
    private LeasingProcessPort leasingProcess;

    @Autowired
    private TaskInboxPort inbox;

    @Test
    void anApprovedApplicationGetsAContract() {
        final ProcessInstanceEvent application = start();
        assertThatUserTask(UserTaskSelectors.byElementId(CHECK_CREDIT_RATING))
                .isCreated()
                .hasCandidateGroup(Role.CREDIT_OFFICER.candidateGroup().value());

        completeCreditCheck(new CheckCreditRatingSubmission(CheckCreditRatingForm.CreditDecision.APPROVE, null));

        assertThat(application)
                .isCompleted()
                .hasCompletedElementsInOrder(
                        CHECK_CREDIT_RATING,
                        FlowNodes.ServiceTaskSendContract.ELEMENT_ID,
                        FlowNodes.EndEventContractSent.ELEMENT_ID)
                .hasVariable(ProcessVariables.APPLICATION_STATUS, ApplicationStatus.CONTRACT_SENT.name());
    }

    @Test
    void aRejectedApplicationGetsTheReason() {
        final ProcessInstanceEvent application = start();

        completeCreditCheck(new CheckCreditRatingSubmission(CheckCreditRatingForm.CreditDecision.REJECT, REASON));

        assertThat(application)
                .isCompleted()
                .hasCompletedElementsInOrder(
                        CHECK_CREDIT_RATING,
                        FlowNodes.ServiceTaskSendRejection.ELEMENT_ID,
                        FlowNodes.EndEventApplicationRejected.ELEMENT_ID)
                .hasVariable(CheckCreditRatingForm.REJECTION_REASON.value(), REASON)
                .hasVariable(ProcessVariables.APPLICATION_STATUS, ApplicationStatus.REJECTED.name());
    }

    /**
     * What the contract prevents: the engine accepts a completion without a decision and takes the default flow. The
     * validator rejects the same submission, so the backend never sends it.
     */
    @Test
    void withoutADecisionTheEngineTakesTheDefaultFlow() {
        final ProcessInstanceEvent application = start();
        final Map<String, Object> noDecision = Map.of();
        assertThat(validator.validate(CheckCreditRatingForm.DEFINITION, noDecision, Map.of()))
                .extracting(error -> error.field() + ":" + error.code())
                .containsExactly(CheckCreditRatingForm.CREDIT_DECISION + ":required");

        processTest.completeUserTask(UserTaskSelectors.byElementId(CHECK_CREDIT_RATING), noDecision);

        assertThat(application)
                .isCompleted()
                .hasCompletedElements(
                        FlowNodes.ServiceTaskSendRejection.ELEMENT_ID, FlowNodes.EndEventApplicationRejected.ELEMENT_ID);
    }

    /**
     * The business id makes a repeated start safe: while the first instance of an application is active, the engine
     * refuses a second one, and the backend finds the first one by the application id.
     */
    @Test
    void anApplicationStartsOnlyOnce() {
        final LeasingApplication application = application();

        final Optional<ProcessInstanceKey> first = leasingProcess.start(application);
        final Optional<ProcessInstanceKey> repeated = leasingProcess.start(application);

        assertThat(first).isPresent();
        assertThat(repeated).isEmpty();
        await().atMost(Duration.ofSeconds(30))
                .untilAsserted(() -> assertThat(leasingProcess.instanceOf(application.applicationId())).isEqualTo(first));
    }

    /**
     * The adapters against the engine: the backend's start variables, the task search, the completion from a domain
     * decision and the outcome read back. A completion the gateway did not understand would end in no rejection.
     */
    @Test
    void theBackendStartsDecidesAndReadsTheOutcome() {
        final ProcessInstanceKey instance = leasingProcess.start(application()).orElseThrow();
        final TaskKey creditCheck = await().atMost(Duration.ofSeconds(30))
                .until(() -> openCreditCheckOf(instance), Optional::isPresent)
                .orElseThrow();

        leasingProcess.completeCreditCheck(
                creditCheck, new UserName("carl"), new CreditDecision.Rejected(new RejectionReason(REASON)));

        await().atMost(Duration.ofSeconds(30))
                .untilAsserted(() -> assertThat(leasingProcess.outcome(instance))
                        .isEqualTo(new ApplicationOutcome(
                                ApplicationStatus.REJECTED, Optional.of(new RejectionReason(REASON)))));
    }

    private ProcessInstanceEvent start() {
        return client.newCreateInstanceCommand()
                .bpmnProcessId(LeasingApplicationProcessApi.PROCESS_ID.getValue())
                .latestVersion()
                .variables(startVariables())
                .send()
                .join();
    }

    private Map<String, Object> startVariables() {
        final LeasingApplicationSubmission form = new LeasingApplicationSubmission(
                "Cargo bike Long John", "E12345", LeasingApplicationForm.LeaseTerm.V_36, new BigDecimal("89.90"));
        final Map<String, Object> variables = new HashMap<>(checked(LeasingApplicationForm.DEFINITION, form));
        variables.put(ProcessVariables.APPLICANT, "sarah");
        return variables;
    }

    private static LeasingApplication application() {
        return new LeasingApplication(
                ApplicationId.random(),
                null,
                new UserName("sarah"),
                new BikeModel("Cargo bike Long John"),
                new EmployeeId("E12345"),
                new LeaseTerm(36),
                new MonthlyRate(new BigDecimal("89.90")),
                Instant.now());
    }

    private Optional<TaskKey> openCreditCheckOf(final ProcessInstanceKey instance) {
        return inbox.openTasks(Set.of(Role.CREDIT_OFFICER.candidateGroup())).stream()
                .filter(task -> task.processInstanceKey().equals(instance))
                .map(OpenTask::key)
                .findFirst();
    }

    private void completeCreditCheck(final CheckCreditRatingSubmission decision) {
        processTest.completeUserTask(
                UserTaskSelectors.byElementId(CHECK_CREDIT_RATING), checked(CheckCreditRatingForm.DEFINITION, decision));
    }

    /** The variables of the submission, after the validator found them valid, as the backend sends them. */
    private Map<String, Object> checked(final FormDefinition form, final FormSubmission submission) {
        final Map<String, Object> variables = submission.toVariables();
        assertThat(validator.validate(form, variables, Map.of())).isEmpty();
        return variables;
    }
}
