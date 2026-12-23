package io.miragon.miravelo.leasing.adapter.outbound.camunda;

import static org.assertj.core.api.Assertions.assertThat;

import io.miragon.miravelo.formsbackendvalidation.runtime.validation.FormSubmissionValidator;
import io.miragon.miravelo.leasing.domain.ApplicationId;
import io.miragon.miravelo.leasing.domain.ApplicationOutcome;
import io.miragon.miravelo.leasing.domain.ApplicationStatus;
import io.miragon.miravelo.leasing.domain.BikeModel;
import io.miragon.miravelo.leasing.domain.CreditDecision;
import io.miragon.miravelo.leasing.domain.EmployeeId;
import io.miragon.miravelo.leasing.domain.LeaseTerm;
import io.miragon.miravelo.leasing.domain.LeasingApplication;
import io.miragon.miravelo.leasing.domain.MonthlyRate;
import io.miragon.miravelo.leasing.domain.RejectionReason;
import io.miragon.miravelo.leasing.domain.UserName;
import io.miragon.miravelo.leasing.forms.CheckCreditRatingForm;
import io.miragon.miravelo.leasing.forms.LeasingApplicationForm;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * The variables the backend sends are what the forms would submit: the validator of each form accepts them. The
 * process test proves on the engine that the gateway takes them.
 */
class ProcessVariablesTest {

    private static final RejectionReason REASON = new RejectionReason("The employer does not take part.");

    private final FormSubmissionValidator validator = new FormSubmissionValidator();

    @Test
    void theStartVariablesAreTheStartFormPlusTheApplicant() {
        final LeasingApplication application = new LeasingApplication(
                ApplicationId.random(),
                null,
                new UserName("sarah"),
                new BikeModel("Gravel bike"),
                new EmployeeId("E12345"),
                new LeaseTerm(36),
                new MonthlyRate(new BigDecimal("59.5")),
                Instant.parse("2026-12-21T10:00:00Z"));

        final Map<String, Object> variables = ProcessVariables.start(application);

        assertThat(variables)
                .containsOnly(
                        Map.entry(LeasingApplicationForm.BIKE_MODEL.value(), "Gravel bike"),
                        Map.entry(LeasingApplicationForm.EMPLOYEE_ID.value(), "E12345"),
                        Map.entry(LeasingApplicationForm.LEASE_TERM.value(), LeasingApplicationForm.LeaseTerm.V_36.value()),
                        Map.entry(LeasingApplicationForm.MONTHLY_RATE.value(), new BigDecimal("59.5")),
                        Map.entry(ProcessVariables.APPLICANT, "sarah"));
        final Map<String, Object> form = new HashMap<>(variables);
        form.remove(ProcessVariables.APPLICANT);
        assertThat(validator.validate(LeasingApplicationForm.DEFINITION, form, Map.of())).isEmpty();
    }

    @Test
    void aDecisionCompletesTheCreditCheckAsItsFormSubmitsIt() {
        final Map<String, Object> approved = ProcessVariables.creditCheck(new CreditDecision.Approved());
        final Map<String, Object> rejected = ProcessVariables.creditCheck(new CreditDecision.Rejected(REASON));

        assertThat(approved)
                .containsOnly(Map.entry(
                        CheckCreditRatingForm.CREDIT_DECISION.value(),
                        CheckCreditRatingForm.CreditDecision.APPROVE.value()));
        assertThat(rejected)
                .containsOnly(
                        Map.entry(
                                CheckCreditRatingForm.CREDIT_DECISION.value(),
                                CheckCreditRatingForm.CreditDecision.REJECT.value()),
                        Map.entry(CheckCreditRatingForm.REJECTION_REASON.value(), REASON.value()));
        assertThat(validator.validate(CheckCreditRatingForm.DEFINITION, approved, Map.of())).isEmpty();
        assertThat(validator.validate(CheckCreditRatingForm.DEFINITION, rejected, Map.of())).isEmpty();
    }

    @Test
    void theOutcomeIsTheStatusOfTheWorkersAndTheReasonOfARejection() {
        assertThat(ProcessVariables.outcome(Map.of())).isEqualTo(ApplicationOutcome.of(ApplicationStatus.IN_CREDIT_CHECK));
        assertThat(ProcessVariables.outcome(Map.of(
                        ProcessVariables.APPLICATION_STATUS, ApplicationStatus.CONTRACT_SENT.name(),
                        CheckCreditRatingForm.REJECTION_REASON.value(), "left over")))
                .isEqualTo(ApplicationOutcome.of(ApplicationStatus.CONTRACT_SENT));
        assertThat(ProcessVariables.outcome(Map.of(
                        ProcessVariables.APPLICATION_STATUS, ApplicationStatus.REJECTED.name(),
                        CheckCreditRatingForm.REJECTION_REASON.value(), REASON.value())))
                .isEqualTo(new ApplicationOutcome(ApplicationStatus.REJECTED, Optional.of(REASON)));
        assertThat(ProcessVariables.outcome(Map.of(ProcessVariables.APPLICATION_STATUS, ApplicationStatus.REJECTED.name())))
                .isEqualTo(ApplicationOutcome.of(ApplicationStatus.REJECTED));
    }
}
