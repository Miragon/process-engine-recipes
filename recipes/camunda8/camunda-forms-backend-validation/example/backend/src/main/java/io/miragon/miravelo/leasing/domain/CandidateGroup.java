package io.miragon.miravelo.leasing.domain;

import java.util.Objects;

/** A group that may work on a user task, as {@code zeebe:assignmentDefinition candidateGroups} names it. */
public record CandidateGroup(String value) {

    public CandidateGroup {
        Objects.requireNonNull(value, "value");
        if (value.isEmpty()) {
            throw new IllegalArgumentException("A candidate group must not be empty");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
