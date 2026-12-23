package io.miragon.miravelo.templates.openapi.spec;

import io.miragon.miravelo.templates.openapi.template.ConnectorProperties;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.Parameter;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Names of the required parameters and required request body fields of an operation, as the spec declares them. */
public final class RequiredFields {

    private RequiredFields() {}

    public static Set<String> of(final OpenAPI openApi, final String operationId) {
        final Set<String> required = new HashSet<>();
        Operations.find(openApi, operationId).ifPresent(operation -> {
            required.addAll(requiredParameters(operation));
            required.addAll(requiredBodyFields(operation));
        });
        return required;
    }

    private static Set<String> requiredParameters(final Operation operation) {
        final Set<String> required = new HashSet<>();
        final List<Parameter> parameters = operation.getParameters() == null ? List.of() : operation.getParameters();
        for (final Parameter parameter : parameters) {
            if (Boolean.TRUE.equals(parameter.getRequired()) && parameter.getName() != null) {
                required.add(parameter.getName());
            }
        }
        return required;
    }

    /** Required fields of the request body; a required body that stays one raw field is required as {@code body}. */
    private static Set<String> requiredBodyFields(final Operation operation) {
        final Set<String> required = new HashSet<>();
        if (operation.getRequestBody() == null || operation.getRequestBody().getContent() == null) {
            return required;
        }
        if (Boolean.TRUE.equals(operation.getRequestBody().getRequired())) {
            required.add(ConnectorProperties.BODY);
        }
        for (final MediaType mediaType : operation.getRequestBody().getContent().values()) {
            final Schema<?> schema = mediaType.getSchema();
            if (schema != null && schema.getRequired() != null) {
                required.addAll(schema.getRequired());
            }
        }
        return required;
    }
}
