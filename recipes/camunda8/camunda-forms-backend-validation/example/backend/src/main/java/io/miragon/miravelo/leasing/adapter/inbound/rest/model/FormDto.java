package io.miragon.miravelo.leasing.adapter.inbound.rest.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.annotation.Nullable;
import java.util.Map;

/**
 * A form ready to render: the UI hands {@code schema} and {@code data} to form-js and knows no field of its own.
 *
 * @param taskKey the task the form completes, null for the start form
 */
@Schema(name = "Form")
public record FormDto(
        @Nullable String taskKey,
        String formId,
        @Schema(description = "The form-js schema of the form") Map<String, Object> schema,
        @Schema(description = "The values of the fields, from the variables of the task") Map<String, Object> data) {}
