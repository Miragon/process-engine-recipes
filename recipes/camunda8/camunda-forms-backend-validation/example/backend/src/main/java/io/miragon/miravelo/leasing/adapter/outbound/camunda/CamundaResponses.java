package io.miragon.miravelo.leasing.adapter.outbound.camunda;

import io.camunda.client.api.command.ClientHttpException;
import io.camunda.client.api.search.response.Variable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import tools.jackson.databind.json.JsonMapper;

/** Between the answers of the Camunda REST API and plain values. */
final class CamundaResponses {

    private static final int NOT_FOUND = 404;

    private CamundaResponses() {}

    /** The variables by name, their JSON read; HashMap, because a variable may hold null. */
    static Map<String, Object> values(final List<Variable> variables, final JsonMapper json) {
        final Map<String, Object> values = new HashMap<>();
        for (final Variable variable : variables) {
            values.put(variable.getName(), json.readValue(variable.getValue(), Object.class));
        }
        return values;
    }

    /** The REST API answers an unknown key with 404; every other failure is an error of the engine. */
    static <T> Optional<T> emptyIfNotFound(final Supplier<T> request) {
        try {
            return Optional.ofNullable(request.get());
        } catch (final ClientHttpException e) {
            if (e.code() == NOT_FOUND) {
                return Optional.empty();
            }
            throw e;
        }
    }
}
