package io.miragon.miravelo.formsbackendvalidation.generator.form;

import static io.miragon.miravelo.formsbackendvalidation.generator.TestForms.writeForm;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.miragon.miravelo.formsbackendvalidation.generator.FormContractException;
import io.miragon.miravelo.formsbackendvalidation.generator.TestForms;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FormReaderTest {

    private static final String FORM_ID = "Form_Test";

    @TempDir
    Path tempDir;

    private final FormReader reader = new FormReader();

    @Test
    void readsTheInputFieldsWithTheirRules() {
        final FormModel form = reader.readAll(TestForms.fixtureDir()).getFirst();

        assertThat(form.formId()).isEqualTo(TestForms.SAMPLE_FORM_ID);
        assertThat(form.resource()).isEqualTo("bpmn/sample/Form_Sample.form");
        assertThat(form.fields())
                .extracting(FormField::key)
                .containsExactly("customerId", "name", "amount", "urgent", "state", "dueDate", "holdReason");
        assertThat(form.editableFields()).extracting(FormField::key).doesNotContain("customerId");
        assertThat(field(form, "name").constraints())
                .containsExactly(
                        new FieldConstraint.MinLength(2),
                        new FieldConstraint.MaxLength(40),
                        new FieldConstraint.Pattern("^[A-Z]"));
        assertThat(field(form, "amount").constraints())
                .containsExactly(
                        new FieldConstraint.Min(BigDecimal.ONE), new FieldConstraint.Max(new BigDecimal("99.5")));
        final FormField state = field(form, "state");
        assertThat(state.options()).containsExactly("open", "on-hold");
        assertThat(state.required()).isTrue();
        assertThat(field(form, "dueDate").type()).isEqualTo(FieldType.DATE);
        assertThat(field(form, "holdReason").hideCondition()).isEqualTo("=state != \"on-hold\"");
    }

    @Test
    void rejectsNestedComponents() {
        assertRejected("{\"type\": \"group\", \"key\": \"address\", \"components\": []}", "nested components");
    }

    @Test
    void rejectsDynamicOptions() {
        assertRejected(
                "{\"type\": \"select\", \"key\": \"state\", \"valuesExpression\": \"=states\"}", "valuesExpression");
        assertRejected("{\"type\": \"select\", \"key\": \"state\", \"valuesKey\": \"states\"}", "valuesKey");
    }

    @Test
    void rejectsDynamicLists() {
        assertRejected("{\"type\": \"dynamiclist\", \"key\": \"items\", \"components\": []}", "nested components");
    }

    @Test
    void rejectsDottedKeys() {
        assertRejected("{\"type\": \"textfield\", \"key\": \"customer.name\"}", "dotted key");
    }

    @Test
    void rejectsOptionValuesThatAreNoStrings() {
        assertRejected(
                "{\"type\": \"select\", \"key\": \"term\", \"values\": [{\"label\": \"24\", \"value\": 24}]}",
                "is no string");
    }

    @Test
    void rejectsFeelInLengthAndReadonly() {
        assertRejected(
                "{\"type\": \"textfield\", \"key\": \"name\", \"validate\": {\"maxLength\": \"=limit\"}}",
                "FEEL expression");
        assertRejected("{\"type\": \"textfield\", \"key\": \"name\", \"readonly\": \"=locked\"}", "readonly");
    }

    @Test
    void rejectsDisabledFields() {
        assertRejected("{\"type\": \"textfield\", \"key\": \"name\", \"disabled\": true}", "disabled");
    }

    @Test
    void rejectsValidationsWrittenInFeel() {
        assertRejected(
                "{\"type\": \"number\", \"key\": \"amount\", \"validate\": {\"max\": \"=limit\"}}", "FEEL expression");
    }

    @Test
    void rejectsUnsupportedComponentTypes() {
        assertRejected("{\"type\": \"taglist\", \"key\": \"tags\"}", "'taglist' is not supported");
    }

    @Test
    void rejectsDatetimeFieldsOtherThanDates() {
        assertRejected("{\"type\": \"datetime\", \"subtype\": \"datetime\", \"key\": \"due\"}", "subtype 'date' only");
    }

    @Test
    void rejectsTwoFieldsWithOneKey() {
        assertRejected(
                "{\"type\": \"textfield\", \"key\": \"name\"}, {\"type\": \"textarea\", \"key\": \"name\"}",
                "used by two components");
    }

    @Test
    void aRequiredFieldWithAHideConditionIsRequiredOnlyWhileShown() {
        final Path formsDir = writeForm(
                tempDir,
                FORM_ID,
                "{\"type\": \"textarea\", \"key\": \"note\", \"validate\": {\"required\": true},"
                        + " \"conditional\": {\"hide\": \"=flag\"}}");

        final FormField note = reader.readAll(formsDir).getFirst().fields().getFirst();

        assertThat(note.required()).isTrue();
        assertThat(note.alwaysRequired()).isFalse();
    }

    @Test
    void rejectsValidationValuesOfTheWrongKind() {
        assertRejected("{\"type\": \"number\", \"key\": \"amount\", \"validate\": {\"min\": \"10\"}}", "invalid value");
    }

    @Test
    void rejectsPatternsJavaCannotCompile() {
        assertRejected(
                "{\"type\": \"textfield\", \"key\": \"code\", \"validate\": {\"pattern\": \"(\"}}", "invalid value");
    }

    @Test
    void rejectsOptionsWithoutValue() {
        assertRejected(
                "{\"type\": \"radio\", \"key\": \"choice\", \"values\": [{\"label\": \"Yes\"}]}",
                "option without a value");
    }

    @Test
    void rejectsFormIdsWithoutTheFormPrefix() {
        final Path formsDir = writeForm(tempDir, "CheckCreditRating", "");

        assertThatThrownBy(() -> reader.readAll(formsDir))
                .isInstanceOf(FormContractException.class)
                .hasMessageContaining("Form_<Name>");
    }

    private void assertRejected(final String components, final String reason) {
        final Path formsDir = writeForm(tempDir, FORM_ID, components);

        assertThatThrownBy(() -> reader.readAll(formsDir))
                .isInstanceOf(FormContractException.class)
                .hasMessageContaining(FORM_ID)
                .hasMessageContaining(reason);
    }

    private static FormField field(final FormModel form, final String key) {
        final List<FormField> fields =
                form.fields().stream().filter(field -> field.key().equals(key)).toList();
        assertThat(fields).hasSize(1);
        return fields.getFirst();
    }
}
