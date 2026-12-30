package io.miragon.miravelo.templates.openapi.spec;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.swagger.v3.oas.models.media.Schema;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Reduces a fully resolved schema to the JSON Schema subset of {@code x-response-schema}: {@code type},
 * {@code properties} and {@code items}. An object without properties (also a map with {@code additionalProperties}
 * or an unresolved {@code oneOf}/{@code anyOf}) is a free object, below which every path is allowed.
 */
final class SchemaProfile {

    static final String TYPE = "type";
    static final String PROPERTIES = "properties";
    static final String ITEMS = "items";
    static final String TYPE_OBJECT = "object";
    static final String TYPE_ARRAY = "array";
    private static final String TYPE_NULL = "null";

    private static final Set<String> SCALAR_TYPES = Set.of("string", "integer", "number", "boolean");

    /** Guards against pathologically deep specs; recursion is cut earlier by the ancestor check. */
    private static final int MAX_DEPTH = 32;

    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

    /**
     * The schemas on the path from the root to the current one. The parser resolves a recursive reference to the
     * same instance, so a schema that is its own ancestor is recursive and becomes a free object.
     */
    private final Set<Schema<?>> ancestors = Collections.newSetFromMap(new IdentityHashMap<>());

    private SchemaProfile() {}

    static ObjectNode of(final Schema<?> schema) {
        return new SchemaProfile().convert(schema);
    }

    private ObjectNode convert(final Schema<?> schema) {
        if (schema == null || ancestors.size() >= MAX_DEPTH || !ancestors.add(schema)) {
            return typed(TYPE_OBJECT);
        }
        try {
            return shape(schema);
        } finally {
            ancestors.remove(schema);
        }
    }

    private ObjectNode shape(final Schema<?> schema) {
        final String type = typeOf(schema);
        if (TYPE_ARRAY.equals(type) || schema.getItems() != null) {
            final ObjectNode array = typed(TYPE_ARRAY);
            array.set(ITEMS, convert(schema.getItems()));
            return array;
        }
        if (type != null && SCALAR_TYPES.contains(type)) {
            return typed(type);
        }
        final ObjectNode object = typed(TYPE_OBJECT);
        final var properties = schema.getProperties();
        if (properties != null && !properties.isEmpty()) {
            final ObjectNode fields = object.putObject(PROPERTIES);
            properties.forEach((name, property) -> fields.set(name, convert(property)));
        }
        return object;
    }

    /**
     * OpenAPI 3.0 carries one {@code type}, 3.1 a set of {@code types}. {@code "null"} in the set only marks the value
     * as nullable ({@code ["string", "null"]} is a string); a set with several other types stays open.
     */
    private static String typeOf(final Schema<?> schema) {
        if (schema.getType() != null) {
            return schema.getType();
        }
        final Set<String> types = schema.getTypes();
        if (types == null) {
            return null;
        }
        final List<String> nonNull =
                types.stream().filter(type -> !TYPE_NULL.equals(type)).toList();
        return nonNull.size() == 1 ? nonNull.getFirst() : null;
    }

    private static ObjectNode typed(final String type) {
        final ObjectNode node = NODES.objectNode();
        node.put(TYPE, type);
        return node;
    }
}
