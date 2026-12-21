package io.miragon.miravelo.leasing.adapter.inbound.rest;

import io.camunda.client.api.command.ClientException;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.UnsupportedFormException;
import io.miragon.miravelo.formsbackendvalidation.runtime.validation.FieldError;
import io.miragon.miravelo.formsbackendvalidation.runtime.validation.FormSubmissionRejectedException;
import io.miragon.miravelo.leasing.adapter.inbound.rest.model.ProblemDto;
import io.miragon.miravelo.leasing.adapter.inbound.rest.model.ProblemDto.Violation;
import io.miragon.miravelo.leasing.application.port.outbound.LeasingProcessPort.StartRefusedException;
import io.miragon.miravelo.leasing.application.service.TaskNotFoundException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Every failure of a controller as a {@link ProblemDto}. */
@RestControllerAdvice
class ProblemAdvice {

    private static final Logger LOG = LoggerFactory.getLogger(ProblemAdvice.class);

    /** The submission breaks the contract of its form: 400 with one violation per rejected value. */
    @ExceptionHandler(FormSubmissionRejectedException.class)
    ResponseEntity<ProblemDto> rejected(final FormSubmissionRejectedException exception) {
        final List<Violation> violations = exception.errors().stream().map(ProblemAdvice::violation).toList();
        return respond(HttpStatus.BAD_REQUEST, "The form submission was rejected", violations);
    }

    /** Completed meanwhile, or meant for other roles: invisible, like in the task list. */
    @ExceptionHandler(TaskNotFoundException.class)
    ResponseEntity<ProblemDto> notFound(final TaskNotFoundException exception) {
        return respond(HttpStatus.NOT_FOUND, exception.getMessage(), List.of());
    }

    /** The deployed process does not match this backend: an element without a handler or another form. */
    @ExceptionHandler(UnsupportedFormException.class)
    ResponseEntity<ProblemDto> unsupported(final UnsupportedFormException exception) {
        return respond(HttpStatus.CONFLICT, exception.getMessage(), List.of());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ProblemDto> unreadable(final HttpMessageNotReadableException exception) {
        return respond(HttpStatus.BAD_REQUEST, "The request body is not readable JSON", List.of());
    }

    /** The engine answered and did not start the process; the backend removed the application again. */
    @ExceptionHandler(StartRefusedException.class)
    ResponseEntity<ProblemDto> startRefused(final StartRefusedException exception) {
        LOG.warn("The engine refused to start an application", exception);
        return respond(HttpStatus.BAD_GATEWAY, "The process engine refused to start the application", List.of());
    }

    /** The engine refused or failed the call, e.g. the task was completed in the meantime. */
    @ExceptionHandler(ClientException.class)
    ResponseEntity<ProblemDto> engine(final ClientException exception) {
        LOG.warn("The engine failed a request", exception);
        return respond(HttpStatus.BAD_GATEWAY, "The process engine could not carry out the request", List.of());
    }

    private static Violation violation(final FieldError error) {
        return new Violation(error.field().value(), error.code().value(), error.params());
    }

    private static ResponseEntity<ProblemDto> respond(
            final HttpStatus status, final String detail, final List<Violation> violations) {
        return ResponseEntity.status(status)
                .contentType(ProblemDto.MEDIA_TYPE)
                .body(ProblemDto.of(status, detail, violations));
    }
}
