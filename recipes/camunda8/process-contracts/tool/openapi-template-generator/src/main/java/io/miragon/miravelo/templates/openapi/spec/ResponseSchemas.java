package io.miragon.miravelo.templates.openapi.spec;

import com.fasterxml.jackson.databind.node.ObjectNode;
import io.miragon.miravelo.templates.openapi.TemplateGenerationException;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.responses.ApiResponse;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The response contract of an operation: the distinct schemas of its 2xx responses ({@code success}) and of all
 * other responses ({@code error}), in the profile of {@link SchemaProfile}. An empty list means that the spec
 * documents no body for that side.
 */
public record ResponseSchemas(List<ObjectNode> success, List<ObjectNode> error) {

    private static final String SUCCESS_STATUS_PREFIX = "2";

    public ResponseSchemas {
        success = List.copyOf(success);
        error = List.copyOf(error);
    }

    public static ResponseSchemas of(final OpenAPI openApi, final String operationId) {
        final Operation operation = Operations.find(openApi, operationId)
                .orElseThrow(() ->
                        new TemplateGenerationException("Operation " + operationId + " is not defined in the spec"));
        // Distinct by JSON equality: JSON and XML media types usually share one schema.
        final Set<ObjectNode> success = new LinkedHashSet<>();
        final Set<ObjectNode> error = new LinkedHashSet<>();
        final Map<String, ApiResponse> responses =
                operation.getResponses() == null ? Map.of() : operation.getResponses();
        responses.forEach((status, response) -> {
            final Set<ObjectNode> side = status.startsWith(SUCCESS_STATUS_PREFIX) ? success : error;
            side.addAll(schemasOf(response));
        });
        return new ResponseSchemas(List.copyOf(success), List.copyOf(error));
    }

    private static List<ObjectNode> schemasOf(final ApiResponse response) {
        final Content content = response.getContent();
        if (content == null) {
            return List.of();
        }
        return content.values().stream()
                .map(MediaType::getSchema)
                .filter(Objects::nonNull)
                .map(SchemaProfile::of)
                .toList();
    }
}
