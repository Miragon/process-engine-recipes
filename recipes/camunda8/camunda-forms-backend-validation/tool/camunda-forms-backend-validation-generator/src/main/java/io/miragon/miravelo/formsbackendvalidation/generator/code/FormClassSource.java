package io.miragon.miravelo.formsbackendvalidation.generator.code;

import static io.miragon.miravelo.formsbackendvalidation.generator.code.GeneratedSource.CLOSE;
import static io.miragon.miravelo.formsbackendvalidation.generator.code.GeneratedSource.INDENT;
import static io.miragon.miravelo.formsbackendvalidation.generator.code.GeneratedSource.RUNTIME_PACKAGE;
import static io.miragon.miravelo.formsbackendvalidation.generator.code.JavaNames.literal;

import io.miragon.miravelo.formsbackendvalidation.generator.FormContractException;
import io.miragon.miravelo.formsbackendvalidation.generator.form.FieldConstraint;
import io.miragon.miravelo.formsbackendvalidation.generator.form.FormField;
import io.miragon.miravelo.formsbackendvalidation.generator.form.FormModel;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * {@code <Stem>Form}: form id, resource, field keys (as the {@code FormId} and {@code FieldKey} of the runtime), one
 * enum per option field, the runtime definition and the contract a form handler declares.
 */
final class FormClassSource {

    private static final Set<String> RESERVED_CONSTANTS = Set.of("FORM_ID", "RESOURCE", "DEFINITION", "CONTRACT");
    private static final String DOUBLE_INDENT = INDENT + INDENT;
    private static final String LIST_SEPARATOR = ", ";
    private static final String FORM_ID_TYPE = "FormId";
    private static final String FIELD_KEY_TYPE = "FieldKey";

    private final FormModel form;
    private final String packageName;

    FormClassSource(final FormModel form, final String packageName) {
        this.form = form;
        this.packageName = packageName;
    }

    static String className(final FormModel form) {
        return JavaNames.typeStem(form.formId()) + "Form";
    }

    GeneratedSource render() {
        final String className = className(form);
        final String content = GeneratedSource.header(form.resource())
                + "package " + packageName + ";\n\n"
                + imports()
                + "/** Contract of the form {@code " + form.formId() + "}: its keys, its options and the definition the"
                + " submission validator checks against. */\n"
                + "public final class " + className + " {\n\n"
                + constants()
                + definition()
                + contract()
                + INDENT + "private " + className + "() {}\n"
                + enums()
                + CLOSE;
        return new GeneratedSource(className, content);
    }

    private static String imports() {
        return Set.of(
                                "com.fasterxml.jackson.annotation.JsonCreator",
                                "com.fasterxml.jackson.annotation.JsonValue",
                                RUNTIME_PACKAGE + ".FieldConstraint",
                                RUNTIME_PACKAGE + ".FieldKey",
                                RUNTIME_PACKAGE + ".FieldType",
                                RUNTIME_PACKAGE + ".FormDefinition",
                                RUNTIME_PACKAGE + ".FormField",
                                RUNTIME_PACKAGE + ".FormId",
                                RUNTIME_PACKAGE + ".RegisteredForm",
                                "java.math.BigDecimal",
                                "java.util.Arrays",
                                "java.util.List")
                        .stream()
                        .sorted()
                        .map(type -> "import " + type + ";\n")
                        .collect(Collectors.joining())
                + "\n";
    }

    private String constants() {
        final StringBuilder constants = new StringBuilder()
                .append(constant(FORM_ID_TYPE, "FORM_ID", typed(FORM_ID_TYPE, form.formId())))
                .append(constant("String", "RESOURCE", literal(form.resource())));
        final Set<String> names = new HashSet<>(RESERVED_CONSTANTS);
        for (final FormField field : form.fields()) {
            final String name = JavaNames.constant(field.key());
            if (!names.add(name)) {
                throw new FormContractException(form.formId() + ", field " + field.key() + ": its constant " + name
                        + " collides with another name of the form");
            }
            constants.append(constant(FIELD_KEY_TYPE, name, typed(FIELD_KEY_TYPE, field.key())));
        }
        return constants.append('\n').toString();
    }

    private static String constant(final String type, final String name, final String initializer) {
        return INDENT + "public static final " + type + " " + name + " = " + initializer + ";\n";
    }

    /** {@code new FieldKey("creditDecision")}: a value type of the runtime around a text. */
    private static String typed(final String type, final String text) {
        return "new " + type + "(" + literal(text) + ")";
    }

    private String definition() {
        final String fields = form.fields().stream()
                .map(field -> DOUBLE_INDENT + INDENT + field(field))
                .collect(Collectors.joining(",\n"));
        return INDENT + "public static final FormDefinition DEFINITION = new FormDefinition(\n"
                + DOUBLE_INDENT + "FORM_ID,\n"
                + DOUBLE_INDENT + "RESOURCE,\n"
                + DOUBLE_INDENT + "List.of(\n" + fields + "));\n\n";
    }

    private String contract() {
        final String submission = SubmissionSource.className(form);
        return INDENT + "/** What a form handler of an element linking this form declares. */\n"
                + INDENT + "public static final RegisteredForm<" + submission + "> CONTRACT =\n"
                + DOUBLE_INDENT + "new RegisteredForm<>(DEFINITION, " + submission + ".class);\n\n";
    }

    private static String field(final FormField field) {
        return "new FormField(" + JavaNames.constant(field.key())
                + ", FieldType." + field.type().name()
                + LIST_SEPARATOR + field.readonly()
                + LIST_SEPARATOR + field.required()
                + LIST_SEPARATOR
                + listOf(field.constraints().stream()
                        .map(FormClassSource::constraint)
                        .toList())
                + LIST_SEPARATOR + literal(field.hideCondition())
                + LIST_SEPARATOR
                + listOf(field.options().stream().map(JavaNames::literal).toList())
                + ")";
    }

    private static String constraint(final FieldConstraint constraint) {
        return switch (constraint) {
            case FieldConstraint.MinLength minLength -> "new FieldConstraint.MinLength(" + minLength.length() + ")";
            case FieldConstraint.MaxLength maxLength -> "new FieldConstraint.MaxLength(" + maxLength.length() + ")";
            case FieldConstraint.Min min ->
                "new FieldConstraint.Min(new BigDecimal(" + literal(min.value().toPlainString()) + "))";
            case FieldConstraint.Max max ->
                "new FieldConstraint.Max(new BigDecimal(" + literal(max.value().toPlainString()) + "))";
            case FieldConstraint.Pattern pattern -> "new FieldConstraint.Pattern(" + literal(pattern.regex()) + ")";
        };
    }

    private static String listOf(final List<String> items) {
        return "List.of(" + String.join(LIST_SEPARATOR, items) + ")";
    }

    private String enums() {
        return form.fields().stream()
                .filter(FormField::hasOptions)
                .map(this::optionEnum)
                .collect(Collectors.joining());
    }

    private String optionEnum(final FormField field) {
        final String type = JavaNames.enumType(field.key());
        final Set<String> names = new HashSet<>();
        final StringBuilder constants = new StringBuilder();
        for (final String option : field.options()) {
            final String name = JavaNames.enumConstant(option);
            if (!names.add(name)) {
                throw new FormContractException(form.formId() + ", field " + field.key() + ": the options yield the"
                        + " Java name " + name + " twice");
            }
            constants
                    .append(constants.isEmpty() ? "" : ",\n")
                    .append(DOUBLE_INDENT)
                    .append(name)
                    .append('(')
                    .append(literal(option))
                    .append(')');
        }
        return "\n" + INDENT + "/** The options of {@code " + field.key() + "}. */\n"
                + INDENT + "public enum " + type + " {\n"
                + constants + ";\n\n"
                + DOUBLE_INDENT + "private final String value;\n\n"
                + DOUBLE_INDENT + type + "(final String value) {\n"
                + DOUBLE_INDENT + INDENT + "this.value = value;\n"
                + DOUBLE_INDENT + "}\n\n"
                + DOUBLE_INDENT + "/** The option value the form submits and the process compares. */\n"
                + DOUBLE_INDENT + "@JsonValue\n"
                + DOUBLE_INDENT + "public String value() {\n"
                + DOUBLE_INDENT + INDENT + "return value;\n"
                + DOUBLE_INDENT + "}\n\n"
                + DOUBLE_INDENT + "@JsonCreator\n"
                + DOUBLE_INDENT + "public static " + type + " fromValue(final String value) {\n"
                + DOUBLE_INDENT + INDENT + "return Arrays.stream(values())\n"
                + DOUBLE_INDENT + DOUBLE_INDENT + ".filter(option -> option.value.equals(value))\n"
                + DOUBLE_INDENT + DOUBLE_INDENT + ".findFirst()\n"
                + DOUBLE_INDENT + DOUBLE_INDENT + ".orElseThrow(() -> new IllegalArgumentException(\n"
                + DOUBLE_INDENT + DOUBLE_INDENT + DOUBLE_INDENT
                + literal("No option of " + field.key() + " in " + form.formId() + ": ") + " + value));\n"
                + DOUBLE_INDENT + CLOSE
                + INDENT + CLOSE;
    }
}
