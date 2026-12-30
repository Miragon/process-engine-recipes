package io.miragon.miravelo.leasing.domain;

import java.util.Objects;

/** The name a user signs in with. */
public record UserName(String value) {

    public UserName {
        Objects.requireNonNull(value, "value");
        if (value.isEmpty()) {
            throw new IllegalArgumentException("A user name must not be empty");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
