package io.miragon.miravelo.formsbackendvalidation.runtime.contract;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A form as its generated contract describes it.
 *
 * @param resource the classpath path of the {@code .form} file
 */
public record FormDefinition(FormId formId, String resource, List<FormField> fields) {

    public FormDefinition {
        Objects.requireNonNull(formId, "formId");
        fields = List.copyOf(fields);
    }

    public Optional<FormField> field(final FieldKey key) {
        return fields.stream().filter(field -> field.key().equals(key)).findFirst();
    }

    /** The keys the form reads from the process to show them: every field, editable or not. */
    public List<FieldKey> keys() {
        return fields.stream().map(FormField::key).toList();
    }
}
