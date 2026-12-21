package io.miragon.miravelo.formsbackendvalidation.runtime.dispatch;

/** The deployment does not match the backend: an element without a handler, or a deployed form other than its contract. */
public class UnsupportedFormException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public UnsupportedFormException(final String detail) {
        super(detail);
    }
}
