package io.miragon.miravelo.formsbackendvalidation.generator.form;

import java.util.List;

/**
 * A form as the generator sees it.
 *
 * @param formId the {@code id} of the form, {@code Form_<Name>}
 * @param resource the classpath path of the form file, e.g. {@code processes/place-order/Form_ApproveOrder.form}
 * @param fields the input fields in the order of the form
 */
public record FormModel(String formId, String resource, List<FormField> fields) {

    public FormModel {
        fields = List.copyOf(fields);
    }

    public List<FormField> editableFields() {
        return fields.stream().filter(FormField::editable).toList();
    }
}
