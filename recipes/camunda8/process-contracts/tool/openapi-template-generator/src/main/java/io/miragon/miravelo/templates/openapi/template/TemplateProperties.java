package io.miragon.miravelo.templates.openapi.template;

import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.BINDING;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.BINDING_ZEEBE_INPUT;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.CONSTRAINTS;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.DESCRIPTION;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.FEEL;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.FEEL_STATIC;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.GROUP;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.ID;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.LABEL;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.MESSAGE;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.NAME;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.NOT_EMPTY;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.OPTIONAL;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.PATTERN;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.TYPE;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.TYPE_HIDDEN;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.TYPE_NUMBER;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.VALUE;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

/** Factories for the properties the post-processing adds to a template. Field order is the order in the file. */
public final class TemplateProperties {

    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

    private TemplateProperties() {}

    /** A hidden input of the given group: fixed value, never shown in the modeler, kept current by the sync. */
    public static ObjectNode hiddenInput(final String name, final String value, final String group) {
        final ObjectNode property = NODES.objectNode();
        property.put(ID, name);
        property.put(GROUP, group);
        property.set(BINDING, inputBinding(name));
        property.put(TYPE, TYPE_HIDDEN);
        property.put(VALUE, value);
        return property;
    }

    /** A mandatory numeric input of the timeout group with a digits-only pattern. */
    public static ObjectNode timeoutProperty(
            final String id, final String label, final String description, final int seconds) {
        final ObjectNode property = NODES.objectNode();
        property.put(ID, id);
        property.put(LABEL, label);
        property.put(DESCRIPTION, description);
        property.put(OPTIONAL, false);
        property.put(VALUE, seconds);
        final ObjectNode constraints = property.putObject(CONSTRAINTS);
        constraints.put(NOT_EMPTY, true);
        final ObjectNode pattern = constraints.putObject(PATTERN);
        pattern.put(VALUE, "^\\d+$");
        pattern.put(MESSAGE, "Must be a number");
        property.put(FEEL, FEEL_STATIC);
        property.put(GROUP, ConnectorProperties.GROUP_TIMEOUT);
        property.set(BINDING, inputBinding(id));
        property.put(TYPE, TYPE_NUMBER);
        return property;
    }

    public static ObjectNode inputBinding(final String name) {
        final ObjectNode binding = NODES.objectNode();
        binding.put(NAME, name);
        binding.put(TYPE, BINDING_ZEEBE_INPUT);
        return binding;
    }
}
