package io.miragon.miravelo.formsbackendvalidation.generator.form;

import java.util.List;

/**
 * An input field of a form.
 *
 * @param key the variable the field reads and writes
 * @param readonly context shown to the user; form-js submits its value, but it is no part of the submission contract
 * @param hideCondition the FEEL expression of {@code conditional.hide}, empty when the field is always shown
 * @param options the option values of a radio or select field, empty for other types
 */
public record FormField(
        String key,
        FieldType type,
        boolean readonly,
        boolean required,
        List<FieldConstraint> constraints,
        String hideCondition,
        List<String> options) {

    public FormField {
        constraints = List.copyOf(constraints);
        options = List.copyOf(options);
    }

    /** A radio or select field: its options become an enum. */
    public boolean hasOptions() {
        return !options.isEmpty();
    }

    /**
     * Required and never hidden: every submission carries a value. A required field with a hide condition is required
     * only while it is shown (form-js skips it when hidden); the validator checks it then, the submission record leaves
     * it optional.
     */
    public boolean alwaysRequired() {
        return required && hideCondition.isBlank();
    }

    /** A field the user fills in; only these are part of the submission. */
    public boolean editable() {
        return !readonly;
    }
}
