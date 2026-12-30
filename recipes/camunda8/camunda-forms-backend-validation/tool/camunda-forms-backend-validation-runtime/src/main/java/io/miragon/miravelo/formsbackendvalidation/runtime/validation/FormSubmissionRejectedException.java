package io.miragon.miravelo.formsbackendvalidation.runtime.validation;

import java.util.List;

/** Submitted values break the contract of the form, or a rule of the use case behind it; {@link #errors()} names them. */
public class FormSubmissionRejectedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient List<FieldError> errors;

    public FormSubmissionRejectedException(final String detail, final List<FieldError> errors) {
        super(detail);
        this.errors = List.copyOf(errors);
    }

    /** A refusal of the use case, turned into field errors of the form. */
    public FormSubmissionRejectedException(final String detail, final List<FieldError> errors, final Throwable cause) {
        super(detail, cause);
        this.errors = List.copyOf(errors);
    }

    public List<FieldError> errors() {
        return errors;
    }
}
