package io.miragon.miravelo.leasing.domain;

import java.util.Objects;
import java.util.Optional;

/**
 * Where a leasing application stands.
 *
 * @param rejectionReason why the credit officer rejected it; only a rejected application can have one
 */
public record ApplicationOutcome(ApplicationStatus status, Optional<RejectionReason> rejectionReason) {

    public ApplicationOutcome {
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(rejectionReason, "rejectionReason");
        if (rejectionReason.isPresent() && status != ApplicationStatus.REJECTED) {
            throw new IllegalArgumentException("Only a rejected application has a rejection reason, not " + status);
        }
    }

    /** An outcome without a rejection reason. */
    public static ApplicationOutcome of(final ApplicationStatus status) {
        return new ApplicationOutcome(status, Optional.empty());
    }
}
