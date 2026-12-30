package io.miragon.miravelo.leasing.domain;

import jakarta.annotation.Nullable;
import java.time.Instant;
import java.util.Objects;

/**
 * A leasing application as the sales person entered it.
 *
 * @param applicationId the id the backend gives the application before it starts the process; also the business id
 *     of the process instance, so a second start of the same application is refused by the engine
 * @param processInstanceKey the instance of the process that decides it; null until the backend knows it
 * @param applicant the sales person who started it
 */
public record LeasingApplication(
        ApplicationId applicationId,
        @Nullable ProcessInstanceKey processInstanceKey,
        UserName applicant,
        BikeModel bikeModel,
        EmployeeId employeeId,
        LeaseTerm leaseTerm,
        MonthlyRate monthlyRate,
        Instant startedAt) {

    public LeasingApplication {
        Objects.requireNonNull(applicationId, "applicationId");
        Objects.requireNonNull(applicant, "applicant");
        Objects.requireNonNull(bikeModel, "bikeModel");
        Objects.requireNonNull(employeeId, "employeeId");
        Objects.requireNonNull(leaseTerm, "leaseTerm");
        Objects.requireNonNull(monthlyRate, "monthlyRate");
        Objects.requireNonNull(startedAt, "startedAt");
    }

    public LeasingApplication withProcessInstance(final ProcessInstanceKey key) {
        return new LeasingApplication(
                applicationId, key, applicant, bikeModel, employeeId, leaseTerm, monthlyRate, startedAt);
    }
}
