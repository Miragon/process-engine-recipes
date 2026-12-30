package io.miragon.miravelo.templates.openapi.template;

/** Template id and name: prefix plus operation id with upper-case first letter, e.g. {@code CreditCheck-GetScore}. */
public final class TemplateId {

    private TemplateId() {}

    public static String of(final String idPrefix, final String operationId) {
        return idPrefix + Character.toUpperCase(operationId.charAt(0)) + operationId.substring(1);
    }
}
