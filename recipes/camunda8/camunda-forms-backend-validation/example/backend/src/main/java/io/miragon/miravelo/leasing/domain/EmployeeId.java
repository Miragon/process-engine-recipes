package io.miragon.miravelo.leasing.domain;

import java.util.Objects;

/** The id under which the employer knows the employee who leases the bike. */
public record EmployeeId(String value) {

    public EmployeeId {
        Objects.requireNonNull(value, "value");
        if (value.isEmpty()) {
            throw new IllegalArgumentException("An employee id must not be empty");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
