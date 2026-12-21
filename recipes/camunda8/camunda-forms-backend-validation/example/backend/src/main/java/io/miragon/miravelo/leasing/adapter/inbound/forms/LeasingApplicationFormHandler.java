package io.miragon.miravelo.leasing.adapter.inbound.forms;

import io.miragon.miravelo.formsbackendvalidation.runtime.contract.RegisteredForm;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.ElementId;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.FormElement;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.ProcessId;
import io.miragon.miravelo.leasing.adapter.process.LeasingApplicationProcessApi;
import io.miragon.miravelo.leasing.adapter.process.LeasingApplicationProcessApi.FlowNodes.StartEventApplicationReceived;
import io.miragon.miravelo.leasing.application.service.LeasingApplicationService;
import io.miragon.miravelo.leasing.application.service.LeasingApplicationService.StartCommand;
import io.miragon.miravelo.leasing.domain.BikeModel;
import io.miragon.miravelo.leasing.domain.EmployeeId;
import io.miragon.miravelo.leasing.domain.LeaseTerm;
import io.miragon.miravelo.leasing.domain.LeasingApplication;
import io.miragon.miravelo.leasing.domain.MonthlyRate;
import io.miragon.miravelo.leasing.domain.UserName;
import io.miragon.miravelo.leasing.forms.LeasingApplicationForm;
import io.miragon.miravelo.leasing.forms.LeasingApplicationSubmission;
import org.springframework.stereotype.Component;

/** {@code Form_LeasingApplication} on the start event: a sales person applies for a bike lease. */
@Component
public class LeasingApplicationFormHandler implements StartFormHandler<LeasingApplicationSubmission> {

    public static final FormElement ELEMENT = new FormElement(
            new ProcessId(LeasingApplicationProcessApi.PROCESS_ID.getValue()),
            new ElementId(StartEventApplicationReceived.ELEMENT_ID));

    private final LeasingApplicationService applications;

    public LeasingApplicationFormHandler(final LeasingApplicationService applications) {
        this.applications = applications;
    }

    @Override
    public FormElement element() {
        return ELEMENT;
    }

    @Override
    public RegisteredForm<LeasingApplicationSubmission> contract() {
        return LeasingApplicationForm.CONTRACT;
    }

    /** The option values of the lease term are months: the form offers them, the domain counts with them. */
    @Override
    public LeasingApplication handle(final LeasingApplicationSubmission application, final UserName applicant) {
        return applications.start(new StartCommand(
                applicant,
                new BikeModel(application.bikeModel()),
                new EmployeeId(application.employeeId()),
                new LeaseTerm(Integer.parseInt(application.leaseTerm().value())),
                new MonthlyRate(application.monthlyRate())));
    }
}
