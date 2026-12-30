package io.miragon.miravelo.formsbackendvalidation.runtime.dispatch;

import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormSubmission;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.RegisteredForm;

/**
 * Handles the submissions of the form linked to one BPMN element. It neither validates nor binds: the
 * {@link FormDispatcher} hands it a submission that keeps the contract, the handler turns it into a use case call.
 *
 * @param <S> the generated submission record of the form
 * @param <C> what the caller hands over besides the values, e.g. the signed-in user
 * @param <R> the result of a submission
 */
public interface FormHandler<S extends FormSubmission, C, R> {

    /** The element whose form this handler takes; one handler per element. */
    FormElement element();

    /** The generated contract of the form the element links, e.g. {@code ApproveOrderForm.CONTRACT}. */
    RegisteredForm<S> contract();

    R handle(S submission, C context);
}
