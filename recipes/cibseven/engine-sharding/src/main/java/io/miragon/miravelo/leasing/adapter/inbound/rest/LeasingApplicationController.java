package io.miragon.miravelo.leasing.adapter.inbound.rest;

import io.miragon.miravelo.leasing.application.domain.ApplicationNotFoundException;
import io.miragon.miravelo.leasing.application.domain.Region;
import io.miragon.miravelo.leasing.application.domain.StepNotOpenException;
import io.miragon.miravelo.leasing.application.port.inbound.ApproveApplicationUseCase;
import io.miragon.miravelo.leasing.application.port.inbound.ConfirmBikeDeliveryUseCase;
import io.miragon.miravelo.leasing.application.port.inbound.SubmitApplicationUseCase;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/applications")
public class LeasingApplicationController {

    private final SubmitApplicationUseCase submitApplication;
    private final ApproveApplicationUseCase approveApplication;
    private final ConfirmBikeDeliveryUseCase confirmBikeDelivery;

    public LeasingApplicationController(
            SubmitApplicationUseCase submitApplication,
            ApproveApplicationUseCase approveApplication,
            ConfirmBikeDeliveryUseCase confirmBikeDelivery) {
        this.submitApplication = submitApplication;
        this.approveApplication = approveApplication;
        this.confirmBikeDelivery = confirmBikeDelivery;
    }

    @PostMapping
    public String submit(@RequestBody ApplicationRequest request) {
        if (request.customerName() == null || request.customerName().isBlank() || request.region() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "customerName and region (NORTH, SOUTH, WEST) are required");
        }
        return submitApplication.submit(request.customerName(), request.region());
    }

    @PostMapping("/{applicationId}/approval")
    public void approve(@PathVariable String applicationId) {
        approveApplication.approve(applicationId);
    }

    @PostMapping("/{applicationId}/delivery")
    public void confirmDelivery(@PathVariable String applicationId) {
        confirmBikeDelivery.confirmDelivery(applicationId);
    }

    @ExceptionHandler
    ProblemDetail applicationNotFound(ApplicationNotFoundException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler
    ProblemDetail stepNotOpen(StepNotOpenException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    }

    public record ApplicationRequest(String customerName, Region region) {
    }
}
