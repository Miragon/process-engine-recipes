package io.miragon.miravelo.formsbackendvalidation.runtime.validation;

import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FieldKey;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormDefinition;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormField;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.camunda.feel.api.EvaluationResult;
import org.camunda.feel.api.FeelEngineApi;
import org.camunda.feel.api.FeelEngineBuilder;

/**
 * Checks a submission against the definition of its form the way form-js 2.x treats it: hidden fields are not submitted
 * and not validated, read-only fields carry context only, editable fields follow their {@code validate} rules. Stricter
 * than form-js where a browser could cheat: a value for a hidden field, a value that is no option of a radio or select
 * and a key the form does not have are rejected.
 *
 * <p>The hide conditions are evaluated with the FEEL engine of Zeebe; form-js uses feelin. For the simple conditions
 * forms should have (a field compared with a literal) both agree. Only the result {@code true} hides a field, as in
 * form-js.
 */
public final class FormSubmissionValidator {

    private static final String FEEL_PREFIX = "=";

    private final FeelEngineApi feel = FeelEngineBuilder.forJava().build();

    /**
     * @param submission the values as the form submits them, by key
     * @param context the variables the form sees besides the submission, i.e. the variables of the user task
     * @throws FormSubmissionRejectedException if a submitted key is empty: it names no field, not even an unknown one
     */
    public List<FieldError> validate(
            final FormDefinition form, final Map<String, Object> submission, final Map<String, Object> context) {
        final Map<String, Object> scope = scope(form, submission, context);
        final List<FieldError> errors = new ArrayList<>();
        for (final String submitted : submission.keySet()) {
            if (submitted.isEmpty()) {
                throw new FormSubmissionRejectedException("The form submission has an empty key", List.of());
            }
            final FieldKey key = new FieldKey(submitted);
            if (form.field(key).isEmpty()) {
                errors.add(FieldError.of(key, ViolationCode.UNKNOWN));
            }
        }
        for (final FormField field : form.fields()) {
            if (!field.readonly()) {
                errors.addAll(check(field, submission.get(field.key().value()), scope));
            }
        }
        return errors;
    }

    /**
     * The submitted values the contract binds: editable, visible and not empty. Read-only values are context the form
     * submits along, hidden fields are not submitted by form-js, and an empty value means the field was left out.
     * Call it after {@link #validate} found no error.
     */
    public Map<String, Object> boundValues(
            final FormDefinition form, final Map<String, Object> submission, final Map<String, Object> context) {
        final Map<String, Object> scope = scope(form, submission, context);
        final Map<String, Object> values = new HashMap<>();
        for (final FormField field : form.fields()) {
            final Object value = submission.get(field.key().value());
            if (!field.readonly() && !FieldRules.isEmpty(field, value) && !isHidden(field, scope)) {
                values.put(field.key().value(), value);
            }
        }
        return values;
    }

    /**
     * What the hide conditions see: the variables of the task plus the submitted values of the editable fields. A
     * submitted read-only value never overrides the variable, so a client cannot flip a condition with it.
     */
    private static Map<String, Object> scope(
            final FormDefinition form, final Map<String, Object> submission, final Map<String, Object> context) {
        // HashMap, not Map.copyOf: a submission may carry null for an empty field.
        final Map<String, Object> scope = new HashMap<>(context);
        for (final FormField field : form.fields()) {
            final String key = field.key().value();
            if (!field.readonly() && submission.containsKey(key)) {
                scope.put(key, submission.get(key));
            }
        }
        return scope;
    }

    private List<FieldError> check(final FormField field, final Object value, final Map<String, Object> scope) {
        if (isHidden(field, scope)) {
            return FieldRules.isEmpty(field, value)
                    ? List.of()
                    : List.of(FieldError.of(field.key(), ViolationCode.HIDDEN));
        }
        return FieldRules.check(field, value);
    }

    private boolean isHidden(final FormField field, final Map<String, Object> scope) {
        if (!field.hasHideCondition()) {
            return false;
        }
        final String condition = field.hideCondition().trim();
        final String body = condition.startsWith(FEEL_PREFIX) ? condition.substring(FEEL_PREFIX.length()) : condition;
        final EvaluationResult result = feel.evaluateExpression(body, scope);
        if (result.isFailure()) {
            throw new IllegalStateException("The hide condition of " + field.key() + " cannot be evaluated: "
                    + result.failure().message());
        }
        return Boolean.TRUE.equals(result.result());
    }
}
