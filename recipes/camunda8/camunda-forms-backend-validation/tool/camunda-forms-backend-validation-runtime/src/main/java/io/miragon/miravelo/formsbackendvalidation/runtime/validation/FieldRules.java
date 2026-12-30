package io.miragon.miravelo.formsbackendvalidation.runtime.validation;

import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FieldConstraint;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FieldKey;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FieldType;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormField;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** The rules of one visible, editable field: required, type, options and constraints, as form-js applies them. */
final class FieldRules {

    private FieldRules() {}

    static List<FieldError> check(final FormField field, final Object value) {
        final List<String> options = field.options();
        if (isEmpty(field, value)) {
            return field.required() ? List.of(FieldError.of(field.key(), ViolationCode.REQUIRED)) : List.of();
        }
        if (!hasType(field.type(), value)) {
            return List.of(FieldError.of(field.key(), ViolationCode.INVALID_TYPE));
        }
        if (field.type().hasOptions() && !options.contains(value)) {
            return List.of(
                    new FieldError(field.key(), ViolationCode.INVALID_OPTION, Map.of(FieldError.ALLOWED, options)));
        }
        final List<FieldError> errors = new ArrayList<>();
        for (final FieldConstraint constraint : field.constraints()) {
            if (!holds(constraint, value)) {
                errors.add(error(field.key(), constraint));
            }
        }
        return errors;
    }

    /** form-js 2.x: null, the empty string, {@code false} and an empty list count as missing. */
    static boolean isEmpty(final FormField field, final Object value) {
        return value == null
                || "".equals(value)
                || Boolean.FALSE.equals(value)
                || value instanceof Collection<?> values && values.isEmpty();
    }

    private static boolean hasType(final FieldType type, final Object value) {
        return switch (type) {
            case NUMBER -> value instanceof Number || value instanceof String text && isNumber(text);
            case CHECKBOX -> value instanceof Boolean;
            case DATE -> value instanceof String text && isDate(text);
            default -> value instanceof String;
        };
    }

    private static boolean holds(final FieldConstraint constraint, final Object value) {
        return switch (constraint) {
            case FieldConstraint.MinLength minLength -> text(value).length() >= minLength.length();
            case FieldConstraint.MaxLength maxLength -> text(value).length() <= maxLength.length();
            case FieldConstraint.Min min -> number(value).compareTo(min.value()) >= 0;
            case FieldConstraint.Max max -> number(value).compareTo(max.value()) <= 0;
            case FieldConstraint.Pattern pattern ->
                Pattern.compile(pattern.regex()).matcher(value.toString()).find();
        };
    }

    private static FieldError error(final FieldKey key, final FieldConstraint constraint) {
        return switch (constraint) {
            case FieldConstraint.MinLength minLength ->
                new FieldError(key, ViolationCode.MIN_LENGTH, Map.of(FieldError.VALUE, minLength.length()));
            case FieldConstraint.MaxLength maxLength ->
                new FieldError(key, ViolationCode.MAX_LENGTH, Map.of(FieldError.VALUE, maxLength.length()));
            case FieldConstraint.Min min ->
                new FieldError(key, ViolationCode.MIN, Map.of(FieldError.VALUE, min.value()));
            case FieldConstraint.Max max ->
                new FieldError(key, ViolationCode.MAX, Map.of(FieldError.VALUE, max.value()));
            case FieldConstraint.Pattern pattern ->
                new FieldError(key, ViolationCode.PATTERN, Map.of(FieldError.VALUE, pattern.regex()));
        };
    }

    /** form-js compares the length of the trimmed text. */
    private static String text(final Object value) {
        return value.toString().trim();
    }

    private static BigDecimal number(final Object value) {
        return new BigDecimal(value.toString());
    }

    private static boolean isNumber(final String text) {
        try {
            new BigDecimal(text);
            return true;
        } catch (final NumberFormatException e) {
            return false;
        }
    }

    private static boolean isDate(final String text) {
        try {
            LocalDate.parse(text);
            return true;
        } catch (final DateTimeParseException e) {
            return false;
        }
    }
}
