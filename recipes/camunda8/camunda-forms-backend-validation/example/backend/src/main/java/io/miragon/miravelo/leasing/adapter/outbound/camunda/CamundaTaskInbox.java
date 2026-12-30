package io.miragon.miravelo.leasing.adapter.outbound.camunda;

import io.camunda.client.CamundaClient;
import io.camunda.client.api.search.enums.UserTaskState;
import io.camunda.client.api.search.response.UserTask;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormId;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.ElementId;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.FormElement;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.ProcessId;
import io.miragon.miravelo.leasing.application.port.outbound.TaskInboxPort;
import io.miragon.miravelo.leasing.application.port.outbound.TaskVariables;
import io.miragon.miravelo.leasing.domain.CandidateGroup;
import io.miragon.miravelo.leasing.domain.ProcessInstanceKey;
import io.miragon.miravelo.leasing.domain.TaskKey;
import io.miragon.miravelo.leasing.domain.TaskName;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** The user tasks on the Camunda 8 REST API: search by candidate group, the linked form, the variables. */
@Component
class CamundaTaskInbox implements TaskInboxPort {

    /** More open tasks per role than a person works through is not what this list is for. */
    private static final int PAGE_LIMIT = 100;

    private final CamundaClient client;
    private final JsonMapper json;

    CamundaTaskInbox(final CamundaClient client, final JsonMapper json) {
        this.client = client;
        this.json = json;
    }

    @Override
    public List<OpenTask> openTasks(final Set<CandidateGroup> candidateGroups) {
        final Map<TaskKey, OpenTask> tasks = new LinkedHashMap<>();
        for (final CandidateGroup group : candidateGroups) {
            client.newUserTaskSearchRequest()
                    .filter(filter -> filter.state(UserTaskState.CREATED).candidateGroup(group.value()))
                    .page(page -> page.limit(PAGE_LIMIT))
                    .send()
                    .join()
                    .items()
                    .forEach(task -> tasks.putIfAbsent(new TaskKey(task.getUserTaskKey()), openTask(task)));
        }
        return tasks.values().stream()
                .sorted(Comparator.comparing(OpenTask::createdAt))
                .toList();
    }

    @Override
    public Optional<OpenTask> openTask(final TaskKey key) {
        return CamundaResponses.emptyIfNotFound(() -> client.newUserTaskGetRequest(key.value()).send().join())
                .filter(task -> task.getState() == UserTaskState.CREATED)
                .map(CamundaTaskInbox::openTask);
    }

    @Override
    public Optional<FormId> formId(final TaskKey key) {
        return CamundaResponses.emptyIfNotFound(
                        () -> client.newUserTaskGetFormRequest(key.value()).send().join())
                .map(form -> form.getFormId())
                .filter(formId -> !formId.isEmpty())
                .map(FormId::new);
    }

    @Override
    public TaskVariables formVariables(final TaskKey key) {
        return new TaskVariables(CamundaResponses.values(
                client.newUserTaskVariableSearchRequest(key.value())
                        .withFullValues()
                        .page(page -> page.limit(PAGE_LIMIT))
                        .send()
                        .join()
                        .items(),
                json));
    }

    private static OpenTask openTask(final UserTask task) {
        return new OpenTask(
                new TaskKey(task.getUserTaskKey()),
                Optional.ofNullable(task.getName()).filter(name -> !name.isEmpty()).map(TaskName::new),
                new ProcessInstanceKey(task.getProcessInstanceKey()),
                new FormElement(new ProcessId(task.getBpmnProcessId()), new ElementId(task.getElementId())),
                task.getCandidateGroups().stream().map(CandidateGroup::new).collect(Collectors.toSet()),
                task.getCreationDate());
    }
}
