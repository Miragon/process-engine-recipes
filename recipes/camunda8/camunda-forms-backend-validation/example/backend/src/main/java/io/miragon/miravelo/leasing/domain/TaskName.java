package io.miragon.miravelo.leasing.domain;

import java.util.Objects;

/** The name of a user task as the model gives it, e.g. "Check credit rating". */
public record TaskName(String value) {

    public TaskName {
        Objects.requireNonNull(value, "value");
        if (value.isEmpty()) {
            throw new IllegalArgumentException("A task name must not be empty");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
