package io.miragon.miravelo.leasing.adapter.inbound.rest;

import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.FormDispatcher;
import io.miragon.miravelo.leasing.adapter.inbound.forms.LeasingApplicationFormHandler;
import io.miragon.miravelo.leasing.adapter.inbound.rest.model.ApplicationDto;
import io.miragon.miravelo.leasing.adapter.inbound.rest.model.ApplicationStartedDto;
import io.miragon.miravelo.leasing.adapter.inbound.rest.model.FormDto;
import io.miragon.miravelo.leasing.adapter.inbound.rest.security.SignedInUser;
import io.miragon.miravelo.leasing.application.port.outbound.FormSchemaPort;
import io.miragon.miravelo.leasing.application.service.LeasingApplicationService;
import io.miragon.miravelo.leasing.application.service.LeasingApplicationService.ApplicationView;
import io.miragon.miravelo.leasing.domain.LeasingApplication;
import io.miragon.miravelo.leasing.domain.ProcessInstanceKey;
import io.miragon.miravelo.leasing.domain.RejectionReason;
import io.miragon.miravelo.leasing.domain.UserName;
import io.miragon.miravelo.leasing.forms.LeasingApplicationForm;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Leasing applications of sales people (role SALES, see SecurityConfiguration): the start form, starting, the outcome. */
@RestController
class ApplicationController {

    private final FormDispatcher<UserName, LeasingApplication> startForms;
    private final LeasingApplicationService applications;
    private final FormSchemaPort schemas;

    ApplicationController(
            final FormDispatcher<UserName, LeasingApplication> startForms,
            final LeasingApplicationService applications,
            final FormSchemaPort schemas) {
        this.startForms = startForms;
        this.applications = applications;
        this.schemas = schemas;
    }

    @GetMapping("/api/applications/form")
    @Operation(operationId = "getApplicationForm", summary = "The start form of a leasing application")
    FormDto getApplicationForm() {
        return new FormDto(
                null,
                LeasingApplicationForm.FORM_ID.value(),
                schemas.schema(LeasingApplicationForm.FORM_ID),
                Map.of());
    }

    @PostMapping("/api/applications")
    @Operation(
            operationId = "startApplication",
            summary = "Submit the start form and start the process",
            description = "The body is what form-js submits; it is checked against the generated contract of the form.")
    @ResponseStatus(HttpStatus.CREATED)
    @ApiResponse(responseCode = "201", description = "Application started")
    ApplicationStartedDto startApplication(
            @RequestBody @Schema(description = "The values of the form fields, by key") final Map<String, Object> values,
            final Authentication user) {
        final LeasingApplication application = startForms.submit(
                LeasingApplicationFormHandler.ELEMENT,
                LeasingApplicationForm.FORM_ID,
                values,
                Map.of(),
                SignedInUser.name(user));
        return new ApplicationStartedDto(application.applicationId().value(), keyOf(application.processInstanceKey()));
    }

    @GetMapping("/api/applications")
    @Operation(operationId = "listApplications", summary = "The applications of the signed-in sales person")
    List<ApplicationDto> listApplications(final Authentication user) {
        return applications.myApplications(SignedInUser.name(user)).stream()
                .map(ApplicationController::dto)
                .toList();
    }

    /** The lease term in months, as the option value of the form; the rejection reason null unless there is one. */
    private static ApplicationDto dto(final ApplicationView view) {
        final LeasingApplication application = view.application();
        return new ApplicationDto(
                application.applicationId().value(),
                keyOf(application.processInstanceKey()),
                application.bikeModel().value(),
                String.valueOf(application.leaseTerm().months()),
                application.monthlyRate().amount(),
                view.outcome().status(),
                view.outcome().rejectionReason().map(RejectionReason::value).orElse(null),
                application.startedAt());
    }

    /** Keys are 64-bit; as strings they survive JavaScript. Null while the backend does not know the instance. */
    private static String keyOf(final ProcessInstanceKey processInstanceKey) {
        return processInstanceKey == null ? null : processInstanceKey.toString();
    }
}
