package io.miragon.miravelo.formsbackendvalidation.runtime.contract;

import java.util.Objects;

/** The {@code key} of a form field: the variable the field reads and writes. */
public record FieldKey(String value) {

    public FieldKey {
        Objects.requireNonNull(value, "value");
        if (value.isEmpty()) {
            throw new IllegalArgumentException("A field key must not be empty");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
