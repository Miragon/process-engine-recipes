package io.miragon.miravelo.leasing.adapter.inbound.rest.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.annotation.Nullable;
import java.time.OffsetDateTime;

/**
 * An open user task in the list.
 *
 * @param key a 64-bit key, as a string: a JavaScript number loses its last digits
 * @param processInstanceKey a 64-bit key, as a string
 */
@Schema(name = "TaskSummary")
public record TaskSummaryDto(String key, @Nullable String name, String processInstanceKey, OffsetDateTime createdAt) {}
