package io.miragon.miravelo.templates.openapi.json;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Optional;
import java.util.function.Predicate;

/** Null-free accessors for the Jackson tree of a template. */
public final class JsonNodes {

    private JsonNodes() {}

    /** The array field, created when missing. */
    public static ArrayNode array(final ObjectNode node, final String field) {
        return node.get(field) instanceof ArrayNode existing ? existing : node.putArray(field);
    }

    public static Optional<String> text(final JsonNode node, final String field) {
        final JsonNode value = node.get(field);
        return value == null || value.isNull() ? Optional.empty() : Optional.of(value.asText());
    }

    /** Whether the text field equals the expected value. */
    public static boolean hasText(final JsonNode node, final String field, final String expected) {
        return text(node, field).filter(expected::equals).isPresent();
    }

    public static Optional<ObjectNode> object(final JsonNode node, final String field) {
        return node.get(field) instanceof ObjectNode object ? Optional.of(object) : Optional.empty();
    }

    public static Optional<ObjectNode> findObject(final ArrayNode array, final Predicate<JsonNode> predicate) {
        for (final JsonNode element : array) {
            if (element instanceof ObjectNode object && predicate.test(object)) {
                return Optional.of(object);
            }
        }
        return Optional.empty();
    }

    /** Index of the first match, or the end of the array when nothing matches. */
    public static int indexOf(final ArrayNode array, final Predicate<JsonNode> predicate) {
        for (int i = 0; i < array.size(); i++) {
            if (predicate.test(array.get(i))) {
                return i;
            }
        }
        return array.size();
    }

    public static void removeIf(final ArrayNode array, final Predicate<JsonNode> predicate) {
        for (int i = array.size() - 1; i >= 0; i--) {
            if (predicate.test(array.get(i))) {
                array.remove(i);
            }
        }
    }
}
