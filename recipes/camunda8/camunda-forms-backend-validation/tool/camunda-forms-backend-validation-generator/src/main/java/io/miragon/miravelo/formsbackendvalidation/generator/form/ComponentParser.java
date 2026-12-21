package io.miragon.miravelo.formsbackendvalidation.generator.form;

import com.fasterxml.jackson.databind.JsonNode;
import io.miragon.miravelo.formsbackendvalidation.generator.FormContractException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Turns the components of a form into fields. The supported components are a whitelist; whatever the contract cannot
 * express (nested components, options from a variable or a FEEL expression, FEEL in a validation or in
 * {@code readonly}, a disabled field, a dotted key, an option value that is no string) is an error, never a silently
 * weaker contract.
 */
final class ComponentParser {

    /** Components without a value: they never reach the submission. */
    private static final Set<String> STATIC_TYPES =
            Set.of("text", "button", "spacer", "separator", "image", "html", "iframe");

    private static final String DATE_SUBTYPE = "date";

    static final String REQUIRED = "required";

    private final String formId;

    private ComponentParser(final String formId) {
        this.formId = formId;
    }

    static List<FormField> fields(final String formId, final JsonNode components) {
        return new ComponentParser(formId).fields(components);
    }

    private List<FormField> fields(final JsonNode components) {
        final List<FormField> fields = new ArrayList<>();
        final Set<String> keys = new HashSet<>();
        for (final JsonNode component : components) {
            if (STATIC_TYPES.contains(component.path("type").asText())) {
                continue;
            }
            final FormField field = field(component);
            if (!keys.add(field.key())) {
                throw error(field.key(), "the key is used by two components");
            }
            fields.add(field);
        }
        return fields;
    }

    private FormField field(final JsonNode component) {
        final String key = component.path("key").asText("");
        if (key.isBlank()) {
            throw error(component.path("id").asText("?"), "an input component without a key");
        }
        if (component.has("components")) {
            throw error(key, "nested components (group, dynamic list) are not supported");
        }
        if (key.contains(".")) {
            throw error(key, "a dotted key (a nested variable) is not supported");
        }
        if (component.has("disabled")) {
            throw error(key, "disabled fields are not supported: form-js never submits them, use readonly");
        }
        final FieldType type = fieldType(component, key);
        final JsonNode validate = component.path("validate");
        final boolean required = validate.path(REQUIRED).asBoolean(false);
        final String hideCondition = component.path("conditional").path("hide").asText("");
        return new FormField(
                key,
                type,
                readonly(component, key),
                required,
                ConstraintParser.constraints(formId, key, validate),
                hideCondition,
                options(component, type, key));
    }

    private FieldType fieldType(final JsonNode component, final String key) {
        final String componentType = component.path("type").asText();
        final FieldType type = FieldType.ofComponentType(componentType)
                .orElseThrow(() -> error(key, "the component type '" + componentType + "' is not supported"));
        if (type == FieldType.DATE && !DATE_SUBTYPE.equals(component.path("subtype").asText())) {
            throw error(key, "datetime is supported with the subtype 'date' only");
        }
        return type;
    }

    private boolean readonly(final JsonNode component, final String key) {
        final JsonNode readonly = component.path("readonly");
        if (readonly.isTextual()) {
            throw error(key, "readonly as a FEEL expression is not supported");
        }
        return readonly.asBoolean(false);
    }

    private List<String> options(final JsonNode component, final FieldType type, final String key) {
        if (!type.hasOptions()) {
            return List.of();
        }
        if (component.has("valuesExpression")) {
            throw error(key, "options from a FEEL expression (valuesExpression) are not supported, list them");
        }
        if (component.has("valuesKey")) {
            throw error(key, "options from a variable (valuesKey) are not supported, list them");
        }
        final List<String> options = new ArrayList<>();
        for (final JsonNode option : component.path("values")) {
            options.add(optionValue(option, key));
        }
        if (options.isEmpty()) {
            throw error(key, "a " + type.componentType() + " needs at least one option");
        }
        return options;
    }

    private String optionValue(final JsonNode option, final String key) {
        final JsonNode value = option.path("value");
        if (value.isMissingNode() || value.isNull()) {
            throw error(key, "an option without a value");
        }
        if (!value.isTextual()) {
            throw error(key, "the option value " + value + " is no string; gateways and the contract compare strings");
        }
        if (value.asText().isEmpty()) {
            throw error(key, "an option without a value");
        }
        return value.asText();
    }

    private FormContractException error(final String field, final String problem) {
        return new FormContractException(formId + ", field " + field + ": " + problem);
    }
}
