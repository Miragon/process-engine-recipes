package io.miragon.miravelo.formsbackendvalidation.runtime.contract;

import java.util.Map;

/** What a user submits in one form; implemented by the generated {@code <Name>Submission} records. */
public interface FormSubmission {

    FormId formId();

    /**
     * The variables the user task completes with, in the shape the form submits them. The boundary to the engine: only
     * adapters that talk to it use this map.
     */
    Map<String, Object> toVariables();
}
