package io.miragon.miravelo.leasing.adapter.inbound.forms;

import io.miragon.miravelo.formsbackendvalidation.runtime.contract.RegisteredForm;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.ElementId;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.FormElement;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.ProcessId;
import io.miragon.miravelo.leasing.adapter.process.LeasingApplicationProcessApi;
import io.miragon.miravelo.leasing.adapter.process.LeasingApplicationProcessApi.FlowNodes.UserTaskCheckCreditRating;
import io.miragon.miravelo.leasing.application.service.CreditCheckService;
import io.miragon.miravelo.leasing.domain.CreditDecision;
import io.miragon.miravelo.leasing.domain.RejectionReason;
import io.miragon.miravelo.leasing.forms.CheckCreditRatingForm;
import io.miragon.miravelo.leasing.forms.CheckCreditRatingSubmission;
import org.springframework.stereotype.Component;

/** {@code Form_CheckCreditRating} on the user task "Check credit rating": a credit officer decides. */
@Component
public class CheckCreditRatingFormHandler implements TaskFormHandler<CheckCreditRatingSubmission> {

    public static final FormElement ELEMENT = new FormElement(
            new ProcessId(LeasingApplicationProcessApi.PROCESS_ID.getValue()),
            new ElementId(UserTaskCheckCreditRating.ELEMENT_ID));

    private final CreditCheckService creditCheck;

    public CheckCreditRatingFormHandler(final CreditCheckService creditCheck) {
        this.creditCheck = creditCheck;
    }

    @Override
    public FormElement element() {
        return ELEMENT;
    }

    @Override
    public RegisteredForm<CheckCreditRatingSubmission> contract() {
        return CheckCreditRatingForm.CONTRACT;
    }

    /** The validator let a rejection through only with its reason: the field is shown and required then. */
    @Override
    public Void handle(final CheckCreditRatingSubmission submission, final TaskFormInput task) {
        // An exhaustive switch over the generated enum: a new or renamed option of the form breaks the compilation here.
        final CreditDecision decision = switch (submission.creditDecision()) {
            case APPROVE -> new CreditDecision.Approved();
            case REJECT -> new CreditDecision.Rejected(new RejectionReason(submission.rejectionReason()));
        };
        creditCheck.decide(task.taskKey(), task.user(), decision);
        return null;
    }
}
