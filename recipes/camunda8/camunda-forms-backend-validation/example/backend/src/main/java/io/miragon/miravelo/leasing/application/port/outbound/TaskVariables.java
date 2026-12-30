package io.miragon.miravelo.leasing.application.port.outbound;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * The variables a user task sees, as the engine holds them. Opaque to the services: they hand them on to the form
 * adapter, which needs them to fill in the form and to evaluate its hide conditions.
 *
 * @param values by name; a value may be null
 */
public record TaskVariables(Map<String, Object> values) {

    public TaskVariables {
        // HashMap, not Map.copyOf: a variable may hold null.
        values = Collections.unmodifiableMap(new HashMap<>(values));
    }
}
