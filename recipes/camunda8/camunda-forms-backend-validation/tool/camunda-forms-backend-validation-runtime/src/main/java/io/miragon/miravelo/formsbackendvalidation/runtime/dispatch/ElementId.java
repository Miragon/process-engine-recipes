package io.miragon.miravelo.formsbackendvalidation.runtime.dispatch;

import java.util.Objects;

/** The {@code id} of a BPMN element within its process, e.g. of a start event or a user task. */
public record ElementId(String value) {

    public ElementId {
        Objects.requireNonNull(value, "value");
        if (value.isEmpty()) {
            throw new IllegalArgumentException("An element id must not be empty");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
