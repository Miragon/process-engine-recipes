package io.miragon.miravelo.formsbackendvalidation.generator.code;

import io.miragon.miravelo.formsbackendvalidation.generator.FormContractException;
import java.util.Locale;
import java.util.regex.Pattern;
import javax.lang.model.SourceVersion;

/** Java names derived from form ids, field keys and option values. */
final class JavaNames {

    private static final String FORM_ID_PREFIX = "Form_";
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z][A-Za-z0-9]*");
    private static final Pattern WORD_BOUNDARY = Pattern.compile("([a-z0-9])([A-Z])");
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^A-Za-z0-9]+");
    private static final String SEPARATOR = "_";
    private static final String DIGIT_PREFIX = "V_";

    private JavaNames() {}

    /** {@code Form_ApproveOrder} -> {@code ApproveOrder}, the stem of the generated class names. */
    static String typeStem(final String formId) {
        final String stem = formId.substring(FORM_ID_PREFIX.length());
        requireIdentifier(stem, "form id " + formId);
        return Character.toUpperCase(stem.charAt(0)) + stem.substring(1);
    }

    /** {@code reviewDecision} -> {@code REVIEW_DECISION}. */
    static String constant(final String key) {
        requireIdentifier(key, "field key " + key);
        return upperSnake(key);
    }

    /** {@code reviewDecision} -> {@code ReviewDecision}, the enum of an option field. */
    static String enumType(final String key) {
        requireIdentifier(key, "field key " + key);
        return Character.toUpperCase(key.charAt(0)) + key.substring(1);
    }

    /** {@code approve} -> {@code APPROVE}, {@code on-hold} -> {@code ON_HOLD}, {@code 1st} -> {@code V_1ST}. */
    static String enumConstant(final String value) {
        final String name = upperSnake(NON_ALPHANUMERIC.matcher(value).replaceAll(SEPARATOR))
                .replaceAll("^_+|_+$", "");
        if (name.isEmpty()) {
            throw new FormContractException("The option value '" + value + "' yields no Java name");
        }
        return Character.isDigit(name.charAt(0)) ? DIGIT_PREFIX + name : name;
    }

    /** A Java string literal with quotes and escapes. */
    static String literal(final String text) {
        return '"'
                + text.replace("\\", "\\\\")
                        .replace("\"", "\\\"")
                        .replace("\n", "\\n")
                        .replace("\r", "\\r")
                + '"';
    }

    private static String upperSnake(final String text) {
        return WORD_BOUNDARY.matcher(text).replaceAll("$1_$2").toUpperCase(Locale.ROOT);
    }

    private static void requireIdentifier(final String name, final String context) {
        if (!IDENTIFIER.matcher(name).matches() || SourceVersion.isKeyword(name)) {
            throw new FormContractException(
                    "The " + context + " is no Java name: letters and digits, starting with a letter, no Java keyword");
        }
    }
}
