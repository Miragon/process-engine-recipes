package io.miragon.miravelo.leasing.domain;

import java.util.Objects;

/** The bike an employee wants to lease, as the sales person entered it. */
public record BikeModel(String value) {

    public BikeModel {
        Objects.requireNonNull(value, "value");
        if (value.isEmpty()) {
            throw new IllegalArgumentException("A bike model must not be empty");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
