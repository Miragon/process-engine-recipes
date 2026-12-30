package io.miragon.miravelo.formsbackendvalidation.generator.code;

import static io.miragon.miravelo.formsbackendvalidation.generator.code.GeneratedSource.CLOSE;
import static io.miragon.miravelo.formsbackendvalidation.generator.code.GeneratedSource.INDENT;
import static io.miragon.miravelo.formsbackendvalidation.generator.code.GeneratedSource.RUNTIME_PACKAGE;

import io.miragon.miravelo.formsbackendvalidation.generator.form.FieldType;
import io.miragon.miravelo.formsbackendvalidation.generator.form.FormField;
import io.miragon.miravelo.formsbackendvalidation.generator.form.FormModel;
import java.util.stream.Collectors;

/**
 * {@code <Stem>Submission}: a record of the editable fields. Fields required whenever the form is submitted are checked
 * in the compact constructor (a required field with a hide condition is optional here, the validator checks it while it
 * is shown),
 * {@code toVariables()} yields what form-js would submit: option values as strings, dates in ISO format, empty fields
 * left out.
 */
final class SubmissionSource {

    private static final String DOUBLE_INDENT = INDENT + INDENT;

    private final FormModel form;
    private final String packageName;
    private final String formClass;

    SubmissionSource(final FormModel form, final String packageName) {
        this.form = form;
        this.packageName = packageName;
        this.formClass = FormClassSource.className(form);
    }

    static String className(final FormModel form) {
        return JavaNames.typeStem(form.formId()) + "Submission";
    }

    GeneratedSource render() {
        final String className = className(form);
        final String content = GeneratedSource.header(form.resource())
                + "package " + packageName + ";\n\n"
                + "import " + RUNTIME_PACKAGE + ".FormId;\n"
                + "import " + RUNTIME_PACKAGE + ".FormSubmission;\n"
                + "import " + RUNTIME_PACKAGE + ".Submissions;\n"
                + "import java.util.LinkedHashMap;\n"
                + "import java.util.Map;\n\n"
                + "/** What a user submits in the form {@code " + form.formId() + "}. */\n"
                + "public record " + className + "(" + components() + ") implements FormSubmission {\n\n"
                + INDENT + "public " + className + " {\n"
                + requiredChecks()
                + INDENT + "}\n\n"
                + INDENT + "@Override\n"
                + INDENT + "public FormId formId() {\n"
                + DOUBLE_INDENT + "return " + formClass + ".FORM_ID;\n"
                + INDENT + "}\n\n"
                + INDENT + "@Override\n"
                + INDENT + "public Map<String, Object> toVariables() {\n"
                + DOUBLE_INDENT + "final Map<String, Object> variables = new LinkedHashMap<>();\n"
                + variablePuts()
                + DOUBLE_INDENT + "return variables;\n"
                + INDENT + CLOSE
                + CLOSE;
        return new GeneratedSource(className, content);
    }

    private String components() {
        return form.editableFields().stream()
                .map(field -> javaType(field) + " " + field.key())
                .collect(Collectors.joining(", "));
    }

    private String javaType(final FormField field) {
        if (field.hasOptions()) {
            return formClass + "." + JavaNames.enumType(field.key());
        }
        return field.type().javaType();
    }

    private String requiredChecks() {
        return form.editableFields().stream()
                .filter(FormField::alwaysRequired)
                .map(field -> DOUBLE_INDENT + "Submissions." + requiredCheck(field) + "(" + field.key() + ", "
                        + formClass + "." + JavaNames.constant(field.key()) + ", " + formClass + ".FORM_ID);\n")
                .collect(Collectors.joining());
    }

    /** The check of the runtime that matches the required rule of form-js for the field type. */
    private static String requiredCheck(final FormField field) {
        return switch (field.type()) {
            case TEXTFIELD, TEXTAREA -> "requireText";
            case CHECKBOX -> "requireChecked";
            default -> "requireValue";
        };
    }

    private String variablePuts() {
        return form.editableFields().stream().map(this::variablePut).collect(Collectors.joining());
    }

    private String variablePut(final FormField field) {
        final String put = "variables.put(" + formClass + "." + JavaNames.constant(field.key()) + ".value(), "
                + variableValue(field) + ");\n";
        if (field.alwaysRequired()) {
            return DOUBLE_INDENT + put;
        }
        return DOUBLE_INDENT + "if (" + field.key() + " != null) {\n"
                + DOUBLE_INDENT + INDENT + put
                + DOUBLE_INDENT + CLOSE;
    }

    private static String variableValue(final FormField field) {
        if (field.hasOptions()) {
            return field.key() + ".value()";
        }
        return field.type() == FieldType.DATE ? field.key() + ".toString()" : field.key();
    }
}
