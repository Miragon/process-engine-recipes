package io.miragon.miravelo.formsbackendvalidation.generator;

/** A form cannot be turned into a contract, a file cannot be read or written, or the contract differs from its lock. */
public final class FormContractException extends RuntimeException {

    public FormContractException(final String message) {
        super(message);
    }

    public FormContractException(final String message, final Throwable cause) {
        super(message, cause);
    }
}
