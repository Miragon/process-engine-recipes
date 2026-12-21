package io.miragon.miravelo.formsbackendvalidation.generator.contract;

import io.miragon.miravelo.formsbackendvalidation.generator.form.FormField;
import io.miragon.miravelo.formsbackendvalidation.generator.form.FormModel;
import java.util.Comparator;
import java.util.List;

/**
 * The part of a form that callers depend on, as hashed into the lock: which fields exist, their type, whether they are
 * required or read-only, and their option values. Labels, texts and layout are left out.
 */
public record FormContract(String formId, List<Field> fields) {

    public FormContract {
        fields = fields.stream().sorted(Comparator.comparing(Field::key)).toList();
    }

    public static FormContract of(final FormModel form) {
        return new FormContract(form.formId(), form.fields().stream().map(Field::of).toList());
    }

    /** One field of the contract; {@code type} is the component type of the form ({@code textfield}, {@code radio}). */
    public record Field(String key, String type, boolean required, boolean readonly, List<String> options) {

        public Field {
            options = List.copyOf(options);
        }

        static Field of(final FormField field) {
            return new Field(
                    field.key(), field.type().componentType(), field.required(), field.readonly(), field.options());
        }
    }
}
