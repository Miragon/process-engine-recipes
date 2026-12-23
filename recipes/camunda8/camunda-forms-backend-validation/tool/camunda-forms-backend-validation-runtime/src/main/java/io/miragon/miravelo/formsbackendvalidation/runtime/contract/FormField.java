package io.miragon.miravelo.formsbackendvalidation.runtime.contract;

import java.util.List;
import java.util.Objects;

/**
 * An input field of a form, as generated from the {@code .form} file.
 *
 * @param key the variable the field reads and writes
 * @param readonly context shown to the user; form-js submits its value, the contract ignores it
 * @param hideCondition the FEEL expression of {@code conditional.hide}, empty when the field is always shown
 * @param options the option values of a radio or select field, empty for other types
 */
public record FormField(
        FieldKey key,
        FieldType type,
        boolean readonly,
        boolean required,
        List<FieldConstraint> constraints,
        String hideCondition,
        List<String> options) {

    public FormField {
        Objects.requireNonNull(key, "key");
        constraints = List.copyOf(constraints);
        options = List.copyOf(options);
    }

    public boolean hasHideCondition() {
        return !hideCondition.isBlank();
    }
}
