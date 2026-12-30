package io.miragon.miravelo.leasing.adapter.outbound.camunda;

import io.camunda.client.CamundaClient;
import io.camunda.client.api.command.ClientHttpException;
import io.camunda.client.api.command.ClientStatusException;
import io.camunda.client.api.search.response.ProcessInstance;
import io.grpc.Status;
import io.miragon.miravelo.leasing.adapter.process.LeasingApplicationProcessApi;
import io.miragon.miravelo.leasing.application.port.outbound.LeasingProcessPort;
import io.miragon.miravelo.leasing.application.port.outbound.LeasingProcessPort.StartRefusedException;
import io.miragon.miravelo.leasing.domain.ApplicationId;
import io.miragon.miravelo.leasing.domain.ApplicationOutcome;
import io.miragon.miravelo.leasing.domain.CreditDecision;
import io.miragon.miravelo.leasing.domain.LeasingApplication;
import io.miragon.miravelo.leasing.domain.ProcessInstanceKey;
import io.miragon.miravelo.leasing.domain.TaskKey;
import io.miragon.miravelo.leasing.domain.UserName;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** The leasing process on the Camunda 8 REST API; {@link ProcessVariables} maps between the domain and its variables. */
@Component
class CamundaLeasingProcess implements LeasingProcessPort {

    private static final int PAGE_LIMIT = 100;

    private final CamundaClient client;
    private final JsonMapper json;

    CamundaLeasingProcess(final CamundaClient client, final JsonMapper json) {
        this.client = client;
        this.json = json;
    }

    /** gRPC codes with which the engine answers that it did not start the instance; the REST API answers 4xx. */
    private static final Set<Status.Code> REFUSED = Set.of(
            Status.Code.INVALID_ARGUMENT,
            Status.Code.NOT_FOUND,
            Status.Code.FAILED_PRECONDITION,
            Status.Code.PERMISSION_DENIED,
            Status.Code.UNAUTHENTICATED);

    /**
     * Starts with the business id. With business id uniqueness enabled on the cluster, the engine refuses a second
     * active instance with the same id with {@code ALREADY_EXISTS} (REST: 409); that start went through before.
     */
    @Override
    public Optional<ProcessInstanceKey> start(final LeasingApplication application) {
        try {
            return Optional.of(new ProcessInstanceKey(client.newCreateInstanceCommand()
                    .bpmnProcessId(LeasingApplicationProcessApi.PROCESS_ID.getValue())
                    .latestVersion()
                    .businessId(application.applicationId().toString())
                    .variables(ProcessVariables.start(application))
                    .send()
                    .join()
                    .getProcessInstanceKey()));
        } catch (final ClientHttpException e) {
            if (e.code() == 409) {
                return Optional.empty();
            }
            if (e.code() >= 400 && e.code() < 500) {
                throw new StartRefusedException("The engine refused to start the process: " + e.getMessage(), e);
            }
            throw e;
        } catch (final ClientStatusException e) {
            if (e.getStatusCode() == Status.Code.ALREADY_EXISTS) {
                return Optional.empty();
            }
            if (REFUSED.contains(e.getStatusCode())) {
                throw new StartRefusedException("The engine refused to start the process: " + e.getMessage(), e);
            }
            throw e;
        }
    }

    @Override
    public Optional<ProcessInstanceKey> instanceOf(final ApplicationId applicationId) {
        return client.newProcessInstanceSearchRequest()
                .filter(filter -> filter.processDefinitionId(LeasingApplicationProcessApi.PROCESS_ID.getValue())
                        .businessId(applicationId.toString()))
                .send()
                .join()
                .items()
                .stream()
                .map(ProcessInstance::getProcessInstanceKey)
                .map(ProcessInstanceKey::new)
                .findFirst();
    }

    /** Assigns the task to the credit officer first, so that the engine records who completed it. */
    @Override
    public void completeCreditCheck(final TaskKey taskKey, final UserName creditOfficer, final CreditDecision decision) {
        client.newAssignUserTaskCommand(taskKey.value())
                .assignee(creditOfficer.value())
                .allowOverride(true)
                .send()
                .join();
        client.newCompleteUserTaskCommand(taskKey.value())
                .variables(ProcessVariables.creditCheck(decision))
                .send()
                .join();
    }

    /** No variables while the search lags behind the start: the instance is in the credit check then. */
    @Override
    public ApplicationOutcome outcome(final ProcessInstanceKey processInstanceKey) {
        return ProcessVariables.outcome(CamundaResponses.values(
                client.newVariableSearchRequest()
                        .filter(filter -> filter.processInstanceKey(processInstanceKey.value()))
                        .withFullValues()
                        .page(page -> page.limit(PAGE_LIMIT))
                        .send()
                        .join()
                        .items(),
                json));
    }
}
