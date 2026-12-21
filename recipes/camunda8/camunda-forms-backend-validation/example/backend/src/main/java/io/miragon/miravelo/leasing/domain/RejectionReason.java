package io.miragon.miravelo.leasing.domain;

import java.util.Objects;

/** Why a credit officer rejected an application. */
public record RejectionReason(String value) {

    public RejectionReason {
        Objects.requireNonNull(value, "value");
        if (value.isEmpty()) {
            throw new IllegalArgumentException("A rejection reason must not be empty");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
