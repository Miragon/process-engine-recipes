package io.miragon.miravelo.leasing.application.port.outbound;

import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormId;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.FormElement;
import io.miragon.miravelo.leasing.domain.CandidateGroup;
import io.miragon.miravelo.leasing.domain.ProcessInstanceKey;
import io.miragon.miravelo.leasing.domain.TaskKey;
import io.miragon.miravelo.leasing.domain.TaskName;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** The open user tasks of the engine. Its search is eventually consistent: a completed task stays for a moment. */
public interface TaskInboxPort {

    /** The open tasks with at least one of the candidate groups, the oldest first. */
    List<OpenTask> openTasks(Set<CandidateGroup> candidateGroups);

    Optional<OpenTask> openTask(TaskKey key);

    /** The id of the form the deployed process links to the task, empty when it links none. */
    Optional<FormId> formId(TaskKey key);

    /** The variables the task sees, for its form. */
    TaskVariables formVariables(TaskKey key);

    /**
     * @param name empty when the model gives the task no name
     * @param element the process and the user task in it
     */
    record OpenTask(
            TaskKey key,
            Optional<TaskName> name,
            ProcessInstanceKey processInstanceKey,
            FormElement element,
            Set<CandidateGroup> candidateGroups,
            OffsetDateTime createdAt) {

        public OpenTask {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(processInstanceKey, "processInstanceKey");
            Objects.requireNonNull(element, "element");
            candidateGroups = Set.copyOf(candidateGroups);
        }
    }
}
