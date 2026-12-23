package io.miragon.miravelo.templates.openapi.spec;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import java.util.Optional;

/** Looks up the operations of a parsed spec. */
public final class Operations {

    private Operations() {}

    /** The operation with the given id, or empty when the spec does not define it. */
    public static Optional<Operation> find(final OpenAPI openApi, final String operationId) {
        if (openApi.getPaths() == null) {
            return Optional.empty();
        }
        for (final PathItem path : openApi.getPaths().values()) {
            for (final Operation operation : path.readOperations()) {
                if (operationId.equals(operation.getOperationId())) {
                    return Optional.of(operation);
                }
            }
        }
        return Optional.empty();
    }
}
