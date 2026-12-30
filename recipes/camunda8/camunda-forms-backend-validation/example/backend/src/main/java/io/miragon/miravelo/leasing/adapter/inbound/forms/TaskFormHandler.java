package io.miragon.miravelo.leasing.adapter.inbound.forms;

import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormSubmission;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.FormHandler;

/** Takes the form of a user task: the checked submission completes the task; there is nothing to answer. */
public interface TaskFormHandler<S extends FormSubmission> extends FormHandler<S, TaskFormInput, Void> {}
