package io.miragon.miravelo.formsbackendvalidation.runtime.contract;

/** A form with a generated contract: its definition and the record its submission binds to. */
public record RegisteredForm<S extends FormSubmission>(FormDefinition definition, Class<S> submissionType) {

    public FormId formId() {
        return definition.formId();
    }
}
