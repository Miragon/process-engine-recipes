package io.miragon.miravelo.leasing.config;

import io.miragon.miravelo.leasing.domain.CandidateGroup;
import java.util.Arrays;
import java.util.Optional;

/**
 * The roles of the back office. A user task names the roles that may work on it as {@code candidateGroups}; the backend
 * shows and completes a task only for users with one of them.
 */
public enum Role {
    /** Starts leasing applications and follows their outcome. */
    SALES(new CandidateGroup("sales")),
    /** Checks the credit rating of an application. */
    CREDIT_OFFICER(new CandidateGroup("credit-officer"));

    private final CandidateGroup candidateGroup;

    Role(final CandidateGroup candidateGroup) {
        this.candidateGroup = candidateGroup;
    }

    /** The name of the role in {@code zeebe:assignmentDefinition candidateGroups}. */
    public CandidateGroup candidateGroup() {
        return candidateGroup;
    }

    public static Optional<Role> ofCandidateGroup(final CandidateGroup candidateGroup) {
        return Arrays.stream(values())
                .filter(role -> role.candidateGroup.equals(candidateGroup))
                .findFirst();
    }
}
