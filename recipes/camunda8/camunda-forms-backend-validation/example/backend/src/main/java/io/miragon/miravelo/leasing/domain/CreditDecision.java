package io.miragon.miravelo.leasing.domain;

import java.util.Objects;

/** What a credit officer decides on an application: approve it, or reject it with a reason. */
public sealed interface CreditDecision {

    record Approved() implements CreditDecision {}

    record Rejected(RejectionReason reason) implements CreditDecision {

        public Rejected {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
