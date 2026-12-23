package io.miragon.miravelo.formsbackendvalidation.runtime.links;

import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormId;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.FormElement;

/** A start event or user task of a model and the id of the form it links. */
public record FormLink(FormElement element, FormId formId) {}
