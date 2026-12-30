package io.miragon.miravelo.leasing.adapter.inbound.forms;

import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormSubmission;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.FormHandler;
import io.miragon.miravelo.leasing.domain.LeasingApplication;
import io.miragon.miravelo.leasing.domain.UserName;

/**
 * Takes the form of a start event: the checked submission starts the process for the signed-in user, whose name it is
 * handed, and answers with the stored application.
 */
public interface StartFormHandler<S extends FormSubmission> extends FormHandler<S, UserName, LeasingApplication> {}
