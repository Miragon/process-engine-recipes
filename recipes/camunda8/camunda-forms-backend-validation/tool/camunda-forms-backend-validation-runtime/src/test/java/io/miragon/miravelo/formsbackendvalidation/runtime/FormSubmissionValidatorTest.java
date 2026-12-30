package io.miragon.miravelo.formsbackendvalidation.runtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FieldConstraint;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FieldKey;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FieldType;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormDefinition;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormField;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormId;
import io.miragon.miravelo.formsbackendvalidation.runtime.validation.FieldError;
import io.miragon.miravelo.formsbackendvalidation.runtime.validation.FormSubmissionRejectedException;
import io.miragon.miravelo.formsbackendvalidation.runtime.validation.FormSubmissionValidator;
import io.miragon.miravelo.formsbackendvalidation.runtime.validation.ViolationCode;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** One test per rule of form-js 2.x the validator mirrors, plus the points where it is stricter than the browser. */
class FormSubmissionValidatorTest {

    private static final String NAME = "name";
    private static final String CODE = "code";
    private static final String AMOUNT = "amount";
    private static final String DECISION = "decision";
    private static final String REASON = "reason";
    private static final String CONTEXT = "context";
    private static final String REJECT = "reject";
    private static final String APPROVE = "approve";

    private static final FormDefinition FORM = new FormDefinition(
            new FormId("Form_Rules"),
            "bpmn/Form_Rules.form",
            List.of(
                    field(NAME, FieldType.TEXTFIELD, true, List.of(
                            new FieldConstraint.MinLength(2), new FieldConstraint.MaxLength(5))),
                    field(CODE, FieldType.TEXTFIELD, false, List.of(new FieldConstraint.Pattern("E\\d{2}"))),
                    field(AMOUNT, FieldType.NUMBER, false, List.of(
                            new FieldConstraint.Min(BigDecimal.ONE), new FieldConstraint.Max(BigDecimal.TEN))),
                    new FormField(
                            new FieldKey(DECISION),
                            FieldType.RADIO,
                            false,
                            true,
                            List.of(),
                            "",
                            List.of(APPROVE, REJECT)),
                    new FormField(
                            new FieldKey(REASON),
                            FieldType.TEXTAREA,
                            false,
                            true,
                            List.of(),
                            "=decision != \"reject\"",
                            List.of()),
                    new FormField(new FieldKey(CONTEXT), FieldType.TEXTFIELD, true, false, List.of(), "", List.of())));

    private final FormSubmissionValidator validator = new FormSubmissionValidator();

    @Test
    void aValidSubmissionPasses() {
        assertThat(validate(Map.of(NAME, "Max", DECISION, APPROVE))).isEmpty();
    }

    @Test
    void requiredRejectsEveryEmptyValueOfFormJs() {
        assertThat(errorsOf(NAME, Map.of(DECISION, APPROVE))).containsExactly(ViolationCode.REQUIRED);
        assertThat(errorsOf(NAME, Map.of(NAME, "", DECISION, APPROVE))).containsExactly(ViolationCode.REQUIRED);
        assertThat(errorsOf(NAME, Map.of(NAME, false, DECISION, APPROVE))).containsExactly(ViolationCode.REQUIRED);
        assertThat(errorsOf(NAME, Map.of(NAME, List.of(), DECISION, APPROVE))).containsExactly(ViolationCode.REQUIRED);
    }

    @Test
    void lengthCountsTheTrimmedValue() {
        assertThat(errorsOf(NAME, Map.of(NAME, " A  ", DECISION, APPROVE))).containsExactly(ViolationCode.MIN_LENGTH);
        assertThat(errorsOf(NAME, Map.of(NAME, "  Maxi  ", DECISION, APPROVE))).isEmpty();
        assertThat(errorsOf(NAME, Map.of(NAME, "Maximilian", DECISION, APPROVE)))
                .containsExactly(ViolationCode.MAX_LENGTH);
    }

    /** form-js tests the pattern with RegExp.test: a match anywhere in the value is enough. */
    @Test
    void patternIsNotAnchored() {
        assertThat(errorsOf(CODE, Map.of(NAME, "Max", DECISION, APPROVE, CODE, "xE12x"))).isEmpty();
        assertThat(errorsOf(CODE, Map.of(NAME, "Max", DECISION, APPROVE, CODE, "E1"))).containsExactly(ViolationCode.PATTERN);
    }

    @Test
    void minAndMaxCompareNumbers() {
        assertThat(errorsOf(AMOUNT, Map.of(NAME, "Max", DECISION, APPROVE, AMOUNT, 0.5))).containsExactly(ViolationCode.MIN);
        assertThat(errorsOf(AMOUNT, Map.of(NAME, "Max", DECISION, APPROVE, AMOUNT, "11"))).containsExactly(ViolationCode.MAX);
        assertThat(errorsOf(AMOUNT, Map.of(NAME, "Max", DECISION, APPROVE, AMOUNT, 10))).isEmpty();
        assertThat(errorsOf(AMOUNT, Map.of(NAME, "Max", DECISION, APPROVE, AMOUNT, "ten")))
                .containsExactly(ViolationCode.INVALID_TYPE);
    }

    @Test
    void rejectsAValueTheFormDoesNotOffer() {
        assertThat(validate(Map.of(NAME, "Max", DECISION, "approved")))
                .containsExactly(new FieldError(
                        new FieldKey(DECISION),
                        ViolationCode.INVALID_OPTION,
                        Map.of(FieldError.ALLOWED, List.of(APPROVE, REJECT))));
    }

    @Test
    void rejectsKeysTheFormDoesNotHave() {
        assertThat(validate(Map.of(NAME, "Max", DECISION, APPROVE, "discount", 5)))
                .containsExactly(FieldError.of(new FieldKey("discount"), ViolationCode.UNKNOWN));
    }

    /** An empty key names no field, not even an unknown one: the whole submission is rejected. */
    @Test
    void rejectsAnEmptyKey() {
        assertThatThrownBy(() -> validate(Map.of(NAME, "Max", DECISION, APPROVE, "", 5)))
                .isInstanceOfSatisfying(
                        FormSubmissionRejectedException.class, rejected -> assertThat(rejected.errors()).isEmpty());
    }

    /** The codes the API sends; the UI turns them into texts. */
    @Test
    void theCodesKeepTheirValues() {
        assertThat(List.of(ViolationCode.values()).stream().map(ViolationCode::value))
                .containsExactly(
                        "required",
                        "minLength",
                        "maxLength",
                        "min",
                        "max",
                        "pattern",
                        "invalidOption",
                        "invalidType",
                        "hidden",
                        "unknown");
    }

    @Test
    void aHiddenFieldIsNotValidatedButMustStayAbsent() {
        assertThat(errorsOf(REASON, Map.of(NAME, "Max", DECISION, APPROVE))).isEmpty();
        assertThat(errorsOf(REASON, Map.of(NAME, "Max", DECISION, APPROVE, REASON, "")))
                .isEmpty();
        assertThat(errorsOf(REASON, Map.of(NAME, "Max", DECISION, APPROVE, REASON, "Too old")))
                .containsExactly(ViolationCode.HIDDEN);
    }

    @Test
    void aShownRequiredFieldIsRequired() {
        assertThat(errorsOf(REASON, Map.of(NAME, "Max", DECISION, REJECT))).containsExactly(ViolationCode.REQUIRED);
        assertThat(errorsOf(REASON, Map.of(NAME, "Max", DECISION, REJECT, REASON, "Too old")))
                .isEmpty();
    }

    /** The hide condition sees the task variables with the submission merged over them. */
    @Test
    void theHideConditionSeesTheSubmissionOverTheTaskVariables() {
        final Map<String, Object> submission = Map.of(NAME, "Max", DECISION, REJECT);

        assertThat(validator.validate(FORM, submission, Map.of(DECISION, APPROVE)))
                .extracting(FieldError::field)
                .containsExactly(new FieldKey(REASON));
    }

    /** Only the FEEL result true hides: null, a number or a failed comparison keep the field shown. */
    @Test
    void onlyTrueHides() {
        final FormDefinition form = new FormDefinition(
                new FormId("Form_Flag"),
                "bpmn/Form_Flag.form",
                List.of(new FormField(
                        new FieldKey(REASON), FieldType.TEXTAREA, false, true, List.of(), "flag", List.of())));

        assertThat(validator.validate(form, Map.of(), Map.of("flag", true))).isEmpty();
        assertThat(validator.validate(form, Map.of(), Map.of("flag", "yes")))
                .extracting(FieldError::code)
                .containsExactly(ViolationCode.REQUIRED);
        assertThat(validator.validate(form, Map.of(), Map.of()))
                .extracting(FieldError::code)
                .containsExactly(ViolationCode.REQUIRED);
    }

    @Test
    void readOnlyValuesAreNeitherCheckedNorBound() {
        final Map<String, Object> submission = new HashMap<>(Map.of(NAME, "Max", DECISION, APPROVE, CONTEXT, "x"));

        assertThat(validate(submission)).isEmpty();
        assertThat(validator.boundValues(FORM, submission, Map.of())).doesNotContainKey(CONTEXT);
    }

    /** A client cannot flip a hide condition with a value for a read-only field: the task variable counts. */
    @Test
    void aSubmittedReadOnlyValueCannotFlipAHideCondition() {
        final FormDefinition form = new FormDefinition(
                new FormId("Form_Status"),
                "bpmn/Form_Status.form",
                List.of(
                        new FormField(
                                new FieldKey(CONTEXT), FieldType.TEXTFIELD, true, false, List.of(), "", List.of()),
                        new FormField(
                                new FieldKey(REASON),
                                FieldType.TEXTAREA,
                                false,
                                false,
                                List.of(),
                                "=context != \"open\"",
                                List.of())));

        assertThat(validator.validate(form, Map.of(CONTEXT, "open", REASON, "x"), Map.of(CONTEXT, "closed")))
                .containsExactly(FieldError.of(new FieldKey(REASON), ViolationCode.HIDDEN));
    }

    @Test
    void boundValuesLeaveOutHiddenAndEmptyValues() {
        final Map<String, Object> submission = Map.of(NAME, "Max", DECISION, APPROVE, REASON, "", CODE, "");

        assertThat(validator.boundValues(FORM, submission, Map.of()))
                .containsOnly(Map.entry(NAME, "Max"), Map.entry(DECISION, APPROVE));
    }

    @Test
    void aHideConditionThatCannotBeEvaluatedIsAnError() {
        final FormDefinition broken = new FormDefinition(
                new FormId("Form_Broken"),
                "bpmn/Form_Broken.form",
                List.of(new FormField(
                        new FieldKey(REASON), FieldType.TEXTAREA, false, false, List.of(), "=(", List.of())));

        assertThatThrownBy(() -> validator.validate(broken, Map.of(REASON, "x"), Map.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(REASON);
    }

    private List<FieldError> validate(final Map<String, Object> submission) {
        return validator.validate(FORM, submission, Map.of());
    }

    private List<ViolationCode> errorsOf(final String key, final Map<String, Object> submission) {
        return validate(submission).stream()
                .filter(error -> error.field().value().equals(key))
                .map(FieldError::code)
                .toList();
    }

    private static FormField field(
            final String key, final FieldType type, final boolean required, final List<FieldConstraint> rules) {
        return new FormField(new FieldKey(key), type, false, required, rules, "", List.of());
    }
}
