package io.miragon.miravelo.templates.openapi.template;

import static io.miragon.miravelo.templates.openapi.json.JsonNodes.array;
import static io.miragon.miravelo.templates.openapi.json.JsonNodes.findObject;
import static io.miragon.miravelo.templates.openapi.json.JsonNodes.hasText;
import static io.miragon.miravelo.templates.openapi.json.JsonNodes.indexOf;
import static io.miragon.miravelo.templates.openapi.json.JsonNodes.object;
import static io.miragon.miravelo.templates.openapi.json.JsonNodes.removeIf;
import static io.miragon.miravelo.templates.openapi.json.JsonNodes.text;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.AUTHENTICATION_PASSWORD;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.AUTHENTICATION_TOKEN;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.AUTHENTICATION_TYPE;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.AUTHENTICATION_USERNAME;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.BASE_URL;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.BASIC_AUTH;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.BEARER_AUTH;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.BODY;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.CONNECTION_TIMEOUT;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.EMPTY_FEEL_EXPRESSION;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.ERROR_EXPRESSION;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.GROUP_AUTHENTICATION;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.GROUP_PARAMETERS;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.GROUP_REQUEST_BODY;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.GROUP_SERVER;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.GROUP_TIMEOUT;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.NO_AUTH;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.OPERATION_ID;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.OPERATION_PATH;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.READ_TIMEOUT;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.RETRY_BACKOFF;
import static io.miragon.miravelo.templates.openapi.template.ConnectorProperties.URL;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.BINDING;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.BINDING_ZEEBE_INPUT;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.CHOICES;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.CONSTRAINTS;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.FEEL;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.FEEL_REQUIRED;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.GROUP;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.GROUPS;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.ID;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.LABEL;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.NAME;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.NOT_EMPTY;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.OPTIONAL;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.PROPERTIES;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.RESPONSE_ERROR;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.RESPONSE_SCHEMA;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.RESPONSE_SUCCESS;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.TYPE;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.TYPE_DROPDOWN;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.TYPE_HIDDEN;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.TYPE_STRING;
import static io.miragon.miravelo.templates.openapi.template.TemplateKeys.VALUE;
import static io.miragon.miravelo.templates.openapi.template.TemplateProperties.hiddenInput;
import static io.miragon.miravelo.templates.openapi.template.TemplateProperties.timeoutProperty;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.miragon.miravelo.templates.openapi.config.FeelValues;
import io.miragon.miravelo.templates.openapi.config.GeneratorConfig;
import io.miragon.miravelo.templates.openapi.spec.ResponseSchemas;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The named post-processing chain that turns the generic proposal of the official generator into a
 * single-operation template of the recipe. Every step is listed in the recipe's AGENTS.md.
 */
public final class TemplatePostProcessor {

    /** A parameter name concatenated into the generated path expression, e.g. {@code +bikeId}. */
    private static final Pattern PATH_PARAMETER = Pattern.compile("\\+([A-Za-z_]\\w*)");

    /** The reference to the base URL input in the generated URL expression {@code = baseUrl + operationPath}. */
    private static final Pattern BASE_URL_REFERENCE = Pattern.compile("\\b" + BASE_URL + "\\b");

    private static final Set<String> BOOLEAN_CHOICES = Set.of("true", "false");
    private static final Set<String> USER_INPUT_GROUPS = Set.of(GROUP_PARAMETERS, GROUP_REQUEST_BODY);

    private final GeneratorConfig config;

    public TemplatePostProcessor(final GeneratorConfig config) {
        this.config = config;
    }

    public void process(
            final ObjectNode template,
            final String operationId,
            final Set<String> requiredFields,
            final ResponseSchemas responseSchemas) {
        final ArrayNode groups = array(template, GROUPS);
        final ArrayNode properties = array(template, PROPERTIES);

        setIdAndName(template, TemplateId.of(config.idPrefix(), operationId));
        replaceAuthentication(groups, properties);
        inlineBaseUrl(properties);
        hideOperationId(properties, operationId);
        stringifyPathParameters(properties);
        dropEmptyBody(properties);
        booleanDropdownsToFeel(properties);
        relaxOptionalFields(properties, requiredFields);
        dropPlaceholderValues(properties);
        setRetryBackoff(properties);
        setDefaultErrorExpression(properties);
        addTimeouts(groups, properties);
        addResponseSchema(template, responseSchemas);
    }

    private static void setIdAndName(final ObjectNode template, final String templateId) {
        template.put(ID, templateId);
        template.put(NAME, templateId);
    }

    /** Replaces the generator's authentication selection with the configured, hidden authentication. */
    private void replaceAuthentication(final ArrayNode groups, final ArrayNode properties) {
        removeIf(groups, group -> hasText(group, ID, GROUP_AUTHENTICATION));
        removeIf(properties, property -> hasText(property, GROUP, GROUP_AUTHENTICATION));

        final GeneratorConfig.Authentication authentication = config.authentication();
        final int insertAt = indexOf(properties, property -> hasText(property, GROUP, GROUP_SERVER));
        switch (authentication.type()) {
            case NONE -> properties.insert(insertAt, hiddenInput(AUTHENTICATION_TYPE, NO_AUTH, GROUP_SERVER));
            case BASIC -> {
                properties.insert(insertAt, hiddenInput(AUTHENTICATION_TYPE, BASIC_AUTH, GROUP_SERVER));
                properties.insert(
                        insertAt + 1,
                        hiddenInput(
                                AUTHENTICATION_USERNAME,
                                FeelValues.asFeelInput(authentication.username()),
                                GROUP_SERVER));
                properties.insert(
                        insertAt + 2,
                        hiddenInput(
                                AUTHENTICATION_PASSWORD,
                                FeelValues.asFeelInput(authentication.password()),
                                GROUP_SERVER));
            }
            case BEARER -> {
                properties.insert(insertAt, hiddenInput(AUTHENTICATION_TYPE, BEARER_AUTH, GROUP_SERVER));
                properties.insert(
                        insertAt + 1,
                        hiddenInput(
                                AUTHENTICATION_TOKEN, FeelValues.asFeelInput(authentication.token()), GROUP_SERVER));
            }
        }
    }

    /**
     * A configured base URL is part of the template, not of the task. It goes straight into the hidden URL
     * expression, {@code =camunda.secrets.BASE_URL + operationPath}, and the separate {@code baseUrl} input is
     * dropped: Camunda 8.10 resolves a {@code camunda.secrets.*} reference only in the input mapping that names it,
     * so {@code = baseUrl + operationPath} would send the unresolved reference.
     */
    private void inlineBaseUrl(final ArrayNode properties) {
        if (config.baseUrl().isBlank()) {
            return;
        }
        removeIf(properties, property -> hasText(property, ID, BASE_URL));
        findObject(properties, p -> isInputBinding(p, URL)).ifPresent(url -> {
            final String value = text(url, VALUE).orElse("");
            final String baseUrl = FeelValues.asFeelOperand(config.baseUrl());
            url.put(VALUE, BASE_URL_REFERENCE.matcher(value).replaceFirst(Matcher.quoteReplacement(baseUrl)));
        });
    }

    /** A single-operation template offers no operation choice: the operation id becomes a fixed hidden value. */
    private static void hideOperationId(final ArrayNode properties, final String operationId) {
        findObject(properties, p -> hasText(p, ID, OPERATION_ID)).ifPresent(property -> {
            hide(property);
            property.put(VALUE, operationId);
            property.remove(CHOICES);
        });
    }

    /** Turns a visible property into a hidden one: no constraints and no FEEL mode apply to a fixed value. */
    private static void hide(final ObjectNode property) {
        property.put(TYPE, TYPE_HIDDEN);
        property.remove(CONSTRAINTS);
        property.remove(FEEL);
    }

    /**
     * The generator builds the path as {@code ="/bike/"+bikeId}. FEEL yields null for string plus number, so a numeric
     * process variable would produce an empty URL; {@code string(bikeId)} works for numbers and strings alike.
     */
    private static void stringifyPathParameters(final ArrayNode properties) {
        findObject(properties, p -> isInputBinding(p, OPERATION_PATH)).ifPresent(path -> {
            final String value = text(path, VALUE).orElse("");
            path.put(VALUE, PATH_PARAMETER.matcher(value).replaceAll("+string($1)"));
        });
    }

    /** The generator emits {@code body = "="} for operations without request body, which is not valid FEEL. */
    private static void dropEmptyBody(final ArrayNode properties) {
        removeIf(
                properties,
                property -> isInputBinding(property, BODY) && hasText(property, VALUE, EMPTY_FEEL_EXPRESSION));
    }

    /**
     * The generator renders boolean fields as a dropdown of the strings "true" and "false", which the modeler stores
     * as strings. A FEEL field stores {@code =true} as a boolean and also allows expressions.
     */
    private static void booleanDropdownsToFeel(final ArrayNode properties) {
        for (final JsonNode property : properties) {
            if (property instanceof ObjectNode field
                    && hasText(field, TYPE, TYPE_DROPDOWN)
                    && hasBooleanChoices(field.get(CHOICES))) {
                field.remove(CHOICES);
                field.put(TYPE, TYPE_STRING);
                field.put(FEEL, FEEL_REQUIRED);
            }
        }
    }

    private static boolean hasBooleanChoices(final JsonNode choices) {
        if (!(choices instanceof ArrayNode array) || array.size() != BOOLEAN_CHOICES.size()) {
            return false;
        }
        final Set<String> values = new HashSet<>();
        for (final JsonNode choice : array) {
            text(choice, VALUE).ifPresent(values::add);
        }
        return values.equals(BOOLEAN_CHOICES);
    }

    /**
     * The generator marks every parameter and body field as required. Fields the spec does not list as required
     * become optional again so that the modeler does not force a value for them.
     */
    private static void relaxOptionalFields(final ArrayNode properties, final Set<String> requiredFields) {
        for (final JsonNode property : properties) {
            if (property instanceof ObjectNode field && isOptionalUserInput(field, requiredFields)) {
                object(field, CONSTRAINTS).ifPresent(constraints -> {
                    constraints.remove(NOT_EMPTY);
                    if (constraints.isEmpty()) {
                        field.remove(CONSTRAINTS);
                    }
                });
                field.put(OPTIONAL, true);
            }
        }
    }

    private static boolean isOptionalUserInput(final ObjectNode field, final Set<String> requiredFields) {
        final boolean userInput =
                text(field, GROUP).map(USER_INPUT_GROUPS::contains).orElse(false);
        if (hasText(field, TYPE, TYPE_HIDDEN) || !userInput) {
            return false;
        }
        return bindingName(field).filter(name -> !requiredFields.contains(name)).isPresent();
    }

    /**
     * The generator fills every parameter and body field with a placeholder such as {@code "string"}. Applied in the
     * modeler, the placeholder lands in the model as a literal and passes every check; without it the field stays
     * empty until the modeler maps a variable.
     */
    private static void dropPlaceholderValues(final ArrayNode properties) {
        for (final JsonNode property : properties) {
            final boolean userInput =
                    text(property, GROUP).map(USER_INPUT_GROUPS::contains).orElse(false);
            if (property instanceof ObjectNode field && userInput && !hasText(field, TYPE, TYPE_HIDDEN)) {
                field.remove(VALUE);
            }
        }
    }

    private void setRetryBackoff(final ArrayNode properties) {
        findObject(properties, p -> hasText(p, ID, RETRY_BACKOFF))
                .ifPresent(property -> property.put(VALUE, config.retryBackoff()));
    }

    /**
     * The error expression stays editable: the configured default is what the modeler and the sync put on a task
     * that has none yet, a task with its own expression keeps it.
     */
    private void setDefaultErrorExpression(final ArrayNode properties) {
        if (config.defaultErrorExpression().isBlank()) {
            return;
        }
        findObject(properties, p -> hasText(p, ID, ERROR_EXPRESSION))
                .ifPresent(property -> property.put(VALUE, config.defaultErrorExpression()));
    }

    private void addTimeouts(final ArrayNode groups, final ArrayNode properties) {
        final ObjectNode group = groups.addObject();
        group.put(ID, GROUP_TIMEOUT);
        group.put(LABEL, "Connection timeout");
        properties.add(timeoutProperty(
                CONNECTION_TIMEOUT,
                "Connection timeout in seconds",
                "Timeout in seconds to establish the connection, or 0 for an infinite timeout",
                config.connectionTimeoutInSeconds()));
        properties.add(timeoutProperty(
                READ_TIMEOUT,
                "Read timeout in seconds",
                "Timeout in seconds to read data from an established connection, or 0 for an infinite timeout",
                config.readTimeoutInSeconds()));
    }

    /** The response contract travels with the template, so the lint rule never reads the spec. */
    private static void addResponseSchema(final ObjectNode template, final ResponseSchemas responseSchemas) {
        final ObjectNode contract = template.putObject(RESPONSE_SCHEMA);
        contract.putArray(RESPONSE_SUCCESS).addAll(responseSchemas.success());
        contract.putArray(RESPONSE_ERROR).addAll(responseSchemas.error());
    }

    private static boolean isInputBinding(final JsonNode property, final String inputName) {
        return object(property, BINDING)
                .filter(binding -> hasText(binding, TYPE, BINDING_ZEEBE_INPUT) && hasText(binding, NAME, inputName))
                .isPresent();
    }

    private static Optional<String> bindingName(final JsonNode property) {
        return object(property, BINDING).flatMap(binding -> text(binding, NAME));
    }
}
