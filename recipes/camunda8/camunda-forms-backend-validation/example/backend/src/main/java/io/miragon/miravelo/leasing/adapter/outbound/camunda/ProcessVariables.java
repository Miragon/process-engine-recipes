package io.miragon.miravelo.leasing.adapter.outbound.camunda;

import io.miragon.miravelo.leasing.domain.ApplicationOutcome;
import io.miragon.miravelo.leasing.domain.ApplicationStatus;
import io.miragon.miravelo.leasing.domain.CreditDecision;
import io.miragon.miravelo.leasing.domain.LeasingApplication;
import io.miragon.miravelo.leasing.domain.RejectionReason;
import io.miragon.miravelo.leasing.forms.CheckCreditRatingForm;
import io.miragon.miravelo.leasing.forms.CheckCreditRatingSubmission;
import io.miragon.miravelo.leasing.forms.LeasingApplicationForm;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Between the domain and the variables of the leasing process. The variables of a form get the keys and the option
 * values of its generated contract, so a renamed key or option breaks the compilation here; the variables no form has
 * are named below.
 */
public final class ProcessVariables {

    /** The start variable that names the sales person; the form does not have it, the backend adds it. */
    public static final String APPLICANT = "applicant";

    /** The variable in which the job workers write the {@link ApplicationStatus} they decided. */
    public static final String APPLICATION_STATUS = "applicationStatus";

    private ProcessVariables() {}

    /** What the start form submits, plus the applicant. */
    static Map<String, Object> start(final LeasingApplication application) {
        final Map<String, Object> variables = new HashMap<>();
        variables.put(LeasingApplicationForm.BIKE_MODEL.value(), application.bikeModel().value());
        variables.put(LeasingApplicationForm.EMPLOYEE_ID.value(), application.employeeId().value());
        variables.put(LeasingApplicationForm.LEASE_TERM.value(), leaseTerm(application).value());
        variables.put(LeasingApplicationForm.MONTHLY_RATE.value(), application.monthlyRate().amount());
        variables.put(APPLICANT, application.applicant().value());
        return variables;
    }

    /** What the form of "Check credit rating" submits for the decision. */
    static Map<String, Object> creditCheck(final CreditDecision decision) {
        final CheckCreditRatingSubmission submission = switch (decision) {
            case CreditDecision.Approved approved ->
                new CheckCreditRatingSubmission(CheckCreditRatingForm.CreditDecision.APPROVE, null);
            case CreditDecision.Rejected rejected ->
                new CheckCreditRatingSubmission(
                        CheckCreditRatingForm.CreditDecision.REJECT, rejected.reason().value());
        };
        return submission.toVariables();
    }

    /**
     * Where an instance stands: the status a job worker wrote, otherwise the credit check; the reason of the credit
     * officer only if the application was rejected.
     */
    static ApplicationOutcome outcome(final Map<String, Object> variables) {
        final ApplicationStatus status = variables.get(APPLICATION_STATUS) instanceof String name
                ? ApplicationStatus.valueOf(name)
                : ApplicationStatus.IN_CREDIT_CHECK;
        final Optional<RejectionReason> reason = status == ApplicationStatus.REJECTED
                        && variables.get(CheckCreditRatingForm.REJECTION_REASON.value()) instanceof String text
                        && !text.isEmpty()
                ? Optional.of(new RejectionReason(text))
                : Optional.empty();
        return new ApplicationOutcome(status, reason);
    }

    /** The lease term as the option of the start form; a term the form does not offer is an error. */
    private static LeasingApplicationForm.LeaseTerm leaseTerm(final LeasingApplication application) {
        return LeasingApplicationForm.LeaseTerm.fromValue(String.valueOf(application.leaseTerm().months()));
    }
}
