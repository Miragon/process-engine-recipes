package io.miragon.miravelo.templates.worker;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The BPMN elements a worker's element template may be applied to. Optional: without it a worker serves a service
 * task.
 *
 * <p>Naming more than one generates one template per element, with the element appended to the template id, the
 * template name and the file name — the same convention the Connector SDK uses.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface WorkerElements {

    WorkerElement[] value();
}
