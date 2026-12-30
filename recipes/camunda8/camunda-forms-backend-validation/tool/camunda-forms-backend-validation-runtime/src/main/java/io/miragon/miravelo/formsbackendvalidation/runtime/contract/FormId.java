package io.miragon.miravelo.formsbackendvalidation.runtime.contract;

import java.util.Objects;

/** The {@code id} of a form, e.g. {@code Form_CheckCreditRating}; a model links the form by it. */
public record FormId(String value) {

    public FormId {
        Objects.requireNonNull(value, "value");
        if (value.isEmpty()) {
            throw new IllegalArgumentException("A form id must not be empty");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
