package io.miragon.miravelo.leasing.application.port.outbound;

import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormId;
import java.util.Map;

/** The form-js schema of a form, as the UI renders it: a JSON document the backend hands on unread. */
public interface FormSchemaPort {

    Map<String, Object> schema(FormId formId);
}
