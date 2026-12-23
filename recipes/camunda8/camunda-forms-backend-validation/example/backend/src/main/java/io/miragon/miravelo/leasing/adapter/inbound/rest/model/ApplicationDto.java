package io.miragon.miravelo.leasing.adapter.inbound.rest.model;

import io.miragon.miravelo.leasing.domain.ApplicationStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.annotation.Nullable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * A leasing application of the signed-in sales person and where it stands.
 *
 * @param processInstanceKey a 64-bit key, as a string; null while the backend does not know the instance
 */
@Schema(name = "Application")
public record ApplicationDto(
        UUID applicationId,
        @Nullable String processInstanceKey,
        String bikeModel,
        String leaseTerm,
        BigDecimal monthlyRate,
        ApplicationStatus status,
        @Nullable String rejectionReason,
        Instant startedAt) {}
