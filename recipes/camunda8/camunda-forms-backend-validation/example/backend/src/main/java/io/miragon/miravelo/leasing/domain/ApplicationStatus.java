package io.miragon.miravelo.leasing.domain;

/** Where a leasing application stands. */
public enum ApplicationStatus {
    /** Stored, but the backend does not know the process instance yet: the start failed or is still unclear. */
    SUBMITTED,
    IN_CREDIT_CHECK,
    CONTRACT_SENT,
    REJECTED
}
