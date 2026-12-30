package io.miragon.miravelo.formsbackendvalidation.runtime.dispatch;

import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormDefinition;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormId;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormSubmission;
import io.miragon.miravelo.formsbackendvalidation.runtime.validation.FieldError;
import io.miragon.miravelo.formsbackendvalidation.runtime.validation.FormSubmissionRejectedException;
import io.miragon.miravelo.formsbackendvalidation.runtime.validation.FormSubmissionValidator;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * From a BPMN element to the handler of its form. The element, not the form, selects the handler: a form linked to two
 * elements has two handlers that share its contract. Before a handler sees a submission, the dispatcher checks that the
 * deployed form is the one the handler expects, validates the values against the contract and binds them.
 *
 * @param <C> what the caller hands over besides the values
 * @param <R> the result of a submission
 */
public final class FormDispatcher<C, R> {

    private final Map<FormElement, FormHandler<?, C, R>> handlers;
    private final SubmissionBinder binder;
    private final FormSubmissionValidator validator = new FormSubmissionValidator();

    public FormDispatcher(final Collection<? extends FormHandler<?, C, R>> handlers, final SubmissionBinder binder) {
        final Map<FormElement, FormHandler<?, C, R>> byElement = new HashMap<>();
        for (final FormHandler<?, C, R> handler : handlers) {
            if (byElement.putIfAbsent(handler.element(), handler) != null) {
                throw new IllegalArgumentException("Two handlers take the form of " + handler.element());
            }
        }
        this.handlers = Map.copyOf(byElement);
        this.binder = binder;
    }

    public Set<FormElement> elements() {
        return handlers.keySet();
    }

    /** The definition of the form of the element, e.g. to show only the values of its fields. */
    public FormDefinition definition(final FormElement element, final FormId deployedFormId) {
        return handler(element, deployedFormId).contract().definition();
    }

    /**
     * @param deployedFormId the form the element links in the deployed process
     * @param values what form-js submits, by key
     * @param variables what the form sees besides: the variables of a user task, the data of a start form
     */
    public R submit(
            final FormElement element,
            final FormId deployedFormId,
            final Map<String, Object> values,
            final Map<String, Object> variables,
            final C context) {
        return submit(handler(element, deployedFormId), values, variables, context);
    }

    private <S extends FormSubmission> R submit(
            final FormHandler<S, C, R> handler,
            final Map<String, Object> values,
            final Map<String, Object> variables,
            final C context) {
        final FormDefinition definition = handler.contract().definition();
        final List<FieldError> errors = validator.validate(definition, values, variables);
        if (!errors.isEmpty()) {
            throw new FormSubmissionRejectedException("The form submission was rejected", errors);
        }
        final S submission = binder.bind(
                validator.boundValues(definition, values, variables),
                handler.contract().submissionType());
        return handler.handle(submission, context);
    }

    private FormHandler<?, C, R> handler(final FormElement element, final FormId deployedFormId) {
        final FormHandler<?, C, R> handler = handlers.get(element);
        if (handler == null) {
            throw new UnsupportedFormException("No handler takes the form of " + element);
        }
        if (!handler.contract().formId().equals(deployedFormId)) {
            throw new UnsupportedFormException("The deployed form of " + element + " is " + deployedFormId
                    + ", its handler expects " + handler.contract().formId());
        }
        return handler;
    }
}
