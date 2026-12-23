package io.miragon.miravelo.leasing.domain;

import java.util.Objects;
import java.util.UUID;

/** The id the backend gives a leasing application before its process starts; also the business id of the instance. */
public record ApplicationId(UUID value) {

    public ApplicationId {
        Objects.requireNonNull(value, "value");
    }

    public static ApplicationId random() {
        return new ApplicationId(UUID.randomUUID());
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
