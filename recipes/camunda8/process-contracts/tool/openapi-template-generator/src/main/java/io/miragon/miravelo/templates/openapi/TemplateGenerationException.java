package io.miragon.miravelo.templates.openapi;

/** A template could not be generated: invalid configuration, unreadable spec, unknown operation or a write failure. */
public final class TemplateGenerationException extends RuntimeException {

    public TemplateGenerationException(final String message) {
        super(message);
    }

    public TemplateGenerationException(final String message, final Throwable cause) {
        super(message, cause);
    }
}
