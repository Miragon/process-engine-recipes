package io.miragon.miravelo.formsbackendvalidation.runtime.dispatch;

import java.util.Objects;

/** The BPMN element a form is linked to: a start event or a user task, named by its process and its id. */
public record FormElement(ProcessId processId, ElementId elementId) {

    public FormElement {
        Objects.requireNonNull(processId, "processId");
        Objects.requireNonNull(elementId, "elementId");
    }

    @Override
    public String toString() {
        return processId + "/" + elementId;
    }
}
