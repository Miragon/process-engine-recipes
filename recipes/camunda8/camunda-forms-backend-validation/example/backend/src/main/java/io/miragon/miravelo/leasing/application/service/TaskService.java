package io.miragon.miravelo.leasing.application.service;

import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormId;
import io.miragon.miravelo.leasing.application.port.outbound.TaskInboxPort;
import io.miragon.miravelo.leasing.application.port.outbound.TaskInboxPort.OpenTask;
import io.miragon.miravelo.leasing.application.port.outbound.TaskVariables;
import io.miragon.miravelo.leasing.domain.CandidateGroup;
import io.miragon.miravelo.leasing.domain.TaskKey;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Which user sees which task: the candidate groups of the task against those of the user's roles. A task of other roles
 * is not found, exactly like one that does not exist, so its key reveals nothing.
 */
@Service
public class TaskService {

    private final TaskInboxPort inbox;

    public TaskService(final TaskInboxPort inbox) {
        this.inbox = inbox;
    }

    public List<OpenTask> openTasks(final Set<CandidateGroup> candidateGroups) {
        return candidateGroups.isEmpty() ? List.of() : inbox.openTasks(candidateGroups);
    }

    /** The task with its form and its variables, if it is open and meant for one of the candidate groups. */
    public VisibleTask visibleTask(final TaskKey key, final Set<CandidateGroup> candidateGroups) {
        final OpenTask task = inbox.openTask(key)
                .filter(open -> !Collections.disjoint(open.candidateGroups(), candidateGroups))
                .orElseThrow(() -> new TaskNotFoundException(key));
        final FormId formId = inbox.formId(key).orElseThrow(() -> new TaskNotFoundException(key));
        return new VisibleTask(task, formId, inbox.formVariables(key));
    }

    /**
     * @param formId the form the deployed process links to the task
     * @param variables what the form of the task sees
     */
    public record VisibleTask(OpenTask task, FormId formId, TaskVariables variables) {}
}
