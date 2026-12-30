package io.miragon.miravelo.formsbackendvalidation.runtime.dispatch;

import java.util.Objects;

/** The {@code id} of a BPMN process, its BPMN process id in Camunda. */
public record ProcessId(String value) {

    public ProcessId {
        Objects.requireNonNull(value, "value");
        if (value.isEmpty()) {
            throw new IllegalArgumentException("A process id must not be empty");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
