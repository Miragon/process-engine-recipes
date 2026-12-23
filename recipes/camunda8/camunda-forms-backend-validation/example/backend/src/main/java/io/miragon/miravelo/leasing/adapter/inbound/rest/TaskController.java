package io.miragon.miravelo.leasing.adapter.inbound.rest;

import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FieldKey;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormDefinition;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.FormDispatcher;
import io.miragon.miravelo.leasing.adapter.inbound.forms.TaskFormInput;
import io.miragon.miravelo.leasing.adapter.inbound.rest.model.FormDto;
import io.miragon.miravelo.leasing.adapter.inbound.rest.model.TaskSummaryDto;
import io.miragon.miravelo.leasing.adapter.inbound.rest.security.SignedInUser;
import io.miragon.miravelo.leasing.application.port.outbound.FormSchemaPort;
import io.miragon.miravelo.leasing.application.port.outbound.TaskInboxPort.OpenTask;
import io.miragon.miravelo.leasing.application.port.outbound.TaskVariables;
import io.miragon.miravelo.leasing.application.service.TaskNotFoundException;
import io.miragon.miravelo.leasing.application.service.TaskService;
import io.miragon.miravelo.leasing.application.service.TaskService.VisibleTask;
import io.miragon.miravelo.leasing.domain.TaskKey;
import io.miragon.miravelo.leasing.domain.TaskName;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The task list: the open tasks of the user's roles, the form of one task, and the submission that completes it. No
 * role annotation: whether a user may see a task is a rule of {@link TaskService}, and a task of other roles is 404.
 */
@RestController
class TaskController {

    private static final String FORM_PATH = "/api/tasks/{taskKey}/form";

    private final TaskService tasks;
    private final FormDispatcher<TaskFormInput, Void> taskForms;
    private final FormSchemaPort schemas;

    TaskController(
            final TaskService tasks, final FormDispatcher<TaskFormInput, Void> taskForms, final FormSchemaPort schemas) {
        this.tasks = tasks;
        this.taskForms = taskForms;
        this.schemas = schemas;
    }

    @GetMapping("/api/tasks")
    @Operation(operationId = "listTasks", summary = "The open user tasks of the signed-in user's roles")
    List<TaskSummaryDto> listTasks(final Authentication user) {
        return tasks.openTasks(SignedInUser.candidateGroups(user)).stream()
                .map(TaskController::summary)
                .toList();
    }

    @GetMapping(FORM_PATH)
    @Operation(operationId = "getTaskForm", summary = "The form of a task with the values of its fields")
    @ApiResponse(responseCode = "200", description = "The form")
    FormDto getTaskForm(@PathVariable final String taskKey, final Authentication user) {
        final VisibleTask task = tasks.visibleTask(key(taskKey), SignedInUser.candidateGroups(user));
        final FormDefinition form = taskForms.definition(task.task().element(), task.formId());
        return new FormDto(
                taskKey, form.formId().value(), schemas.schema(form.formId()), fieldValues(form, task.variables()));
    }

    @PostMapping(FORM_PATH)
    @Operation(
            operationId = "submitTaskForm",
            summary = "Submit the form and complete the task",
            description = "The body is what form-js submits; it is checked against the generated contract of the form.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "204", description = "Task completed")
    void submitTaskForm(
            @PathVariable final String taskKey,
            @RequestBody @Schema(description = "The values of the form fields, by key") final Map<String, Object> values,
            final Authentication user) {
        final TaskKey key = key(taskKey);
        final VisibleTask task = tasks.visibleTask(key, SignedInUser.candidateGroups(user));
        // The element the engine reports selects the handler; the client never names it.
        taskForms.submit(
                task.task().element(),
                task.formId(),
                values,
                task.variables().values(),
                new TaskFormInput(key, SignedInUser.name(user)));
    }

    /** Keys are 64-bit; as strings they survive JavaScript. */
    private static TaskSummaryDto summary(final OpenTask task) {
        return new TaskSummaryDto(
                task.key().toString(),
                task.name().map(TaskName::value).orElse(null),
                task.processInstanceKey().toString(),
                task.createdAt());
    }

    /** Only the keys of the form, never the rest of the process; HashMap: a variable may hold null. */
    private static Map<String, Object> fieldValues(final FormDefinition form, final TaskVariables variables) {
        final Map<String, Object> values = new HashMap<>();
        for (final FieldKey key : form.keys()) {
            if (variables.values().containsKey(key.value())) {
                values.put(key.value(), variables.values().get(key.value()));
            }
        }
        return values;
    }

    /** A key that is no number names no task; such a request gets the 404 of the key -1, which never exists. */
    private static TaskKey key(final String text) {
        try {
            return new TaskKey(Long.parseLong(text));
        } catch (final NumberFormatException e) {
            throw new TaskNotFoundException(new TaskKey(-1));
        }
    }
}
