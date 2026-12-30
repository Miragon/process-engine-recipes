package io.miragon.miravelo.templates.openapi.config;

/**
 * Values of the config as they go into a template: a value that starts with {@code =} is a FEEL expression, for
 * example the secret reference {@code =camunda.secrets.TOKEN}; any other value is a string literal.
 */
public final class FeelValues {

    private static final String FEEL_PREFIX = "=";

    private FeelValues() {}

    public static boolean isExpression(final String value) {
        return value.startsWith(FEEL_PREFIX);
    }

    /** The value as the source of a FEEL input: an expression stays as it is, a literal becomes a FEEL string. */
    public static String asFeelInput(final String value) {
        return FEEL_PREFIX + asFeelOperand(value);
    }

    /**
     * The value as an operand inside a larger FEEL expression, without the leading {@code =}: the expression itself,
     * or the literal as a quoted FEEL string.
     */
    public static String asFeelOperand(final String value) {
        if (isExpression(value)) {
            return value.substring(FEEL_PREFIX.length()).strip();
        }
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
