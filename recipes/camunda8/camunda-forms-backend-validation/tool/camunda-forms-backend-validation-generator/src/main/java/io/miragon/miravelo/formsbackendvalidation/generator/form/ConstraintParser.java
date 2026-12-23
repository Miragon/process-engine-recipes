package io.miragon.miravelo.formsbackendvalidation.generator.form;

import com.fasterxml.jackson.databind.JsonNode;
import io.miragon.miravelo.formsbackendvalidation.generator.FormContractException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Turns the {@code validate} block of a field into constraints. Only static values of the known rules are accepted:
 * a FEEL expression, an unknown rule or a value of the wrong kind would silently weaken the contract.
 */
final class ConstraintParser {

    private static final String FEEL_PREFIX = "=";

    /** Validation keys that only change messages in the UI. */
    private static final Set<String> MESSAGE_KEYS = Set.of("patternErrorMessage");

    private static final Map<String, Function<JsonNode, FieldConstraint>> CONSTRAINTS = Map.of(
            "minLength", value -> new FieldConstraint.MinLength(value.asInt()),
            "maxLength", value -> new FieldConstraint.MaxLength(value.asInt()),
            "min", value -> new FieldConstraint.Min(value.decimalValue()),
            "max", value -> new FieldConstraint.Max(value.decimalValue()),
            "pattern", value -> new FieldConstraint.Pattern(value.asText()));

    /** What a static value of each rule must be. */
    private static final Map<String, Predicate<JsonNode>> VALID_VALUES = Map.of(
            "minLength", JsonNode::isIntegralNumber,
            "maxLength", JsonNode::isIntegralNumber,
            "min", JsonNode::isNumber,
            "max", JsonNode::isNumber,
            "pattern", ConstraintParser::isJavaRegex);

    private ConstraintParser() {}

    static List<FieldConstraint> constraints(final String formId, final String key, final JsonNode validate) {
        final List<FieldConstraint> constraints = new ArrayList<>();
        for (final Map.Entry<String, JsonNode> rule : validate.properties()) {
            final String name = rule.getKey();
            if (!ComponentParser.REQUIRED.equals(name) && !MESSAGE_KEYS.contains(name)) {
                constraints.add(constraint(formId + ", field " + key + ": the validation '" + name + "' ", rule));
            }
        }
        return constraints;
    }

    private static FieldConstraint constraint(final String context, final Map.Entry<String, JsonNode> rule) {
        final String name = rule.getKey();
        final JsonNode value = rule.getValue();
        if (!CONSTRAINTS.containsKey(name)) {
            throw new FormContractException(context + "is not supported");
        }
        if (value.asText().startsWith(FEEL_PREFIX)) {
            throw new FormContractException(context + "is a FEEL expression, only static values are supported");
        }
        if (!VALID_VALUES.get(name).test(value)) {
            throw new FormContractException(context + "has an invalid value: " + value);
        }
        return CONSTRAINTS.get(name).apply(value);
    }

    /** The pattern also has to work in Java: the backend validates submissions with java.util.regex. */
    private static boolean isJavaRegex(final JsonNode value) {
        if (!value.isTextual()) {
            return false;
        }
        try {
            Pattern.compile(value.asText());
            return true;
        } catch (final PatternSyntaxException e) {
            return false;
        }
    }
}
