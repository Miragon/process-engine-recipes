package io.miragon.miravelo.formsbackendvalidation.runtime.validation;

import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FieldKey;
import java.util.Map;
import java.util.Objects;

/**
 * A rejected value of a submission. The UI turns {@code code} and {@code params} into a text; it needs no knowledge of
 * the form.
 *
 * @param params the values the message needs, e.g. {@code {"value": 3}} for {@link ViolationCode#MIN_LENGTH}
 */
public record FieldError(FieldKey field, ViolationCode code, Map<String, Object> params) {

    /** The param that holds the limit of {@code min}, {@code max} and the length rules, e.g. {@code {"value": 3}}. */
    public static final String VALUE = "value";

    /** The param that lists the options of an {@link ViolationCode#INVALID_OPTION}. */
    public static final String ALLOWED = "allowed";

    public FieldError {
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(code, "code");
        params = Map.copyOf(params);
    }

    public static FieldError of(final FieldKey field, final ViolationCode code) {
        return new FieldError(field, code, Map.of());
    }
}
