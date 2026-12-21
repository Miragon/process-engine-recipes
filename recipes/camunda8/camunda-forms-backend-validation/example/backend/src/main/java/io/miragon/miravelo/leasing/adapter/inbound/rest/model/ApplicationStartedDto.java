package io.miragon.miravelo.leasing.adapter.inbound.rest.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.annotation.Nullable;
import java.util.UUID;

/**
 * @param applicationId the id of the stored application, also the business id of its process instance
 * @param processInstanceKey a 64-bit key, as a string; null if the start stayed unclear and the instance shows up later
 */
@Schema(name = "ApplicationStarted")
public record ApplicationStartedDto(UUID applicationId, @Nullable String processInstanceKey) {}
