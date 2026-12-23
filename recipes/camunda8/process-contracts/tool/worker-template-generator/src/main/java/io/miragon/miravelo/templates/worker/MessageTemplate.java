package io.miragon.miravelo.templates.worker;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares that a class describes a message event of the process, so its element template fixes the message name
 * — and, for the events that correlate to a running instance, the correlation key.
 *
 * <p>Put it next to {@code @ElementTemplate} on the type that stands for the message: the record the publisher
 * binds, or the component that publishes it. Unlike a job worker there is nothing to scan for here, because
 * publishing a message is a call and not a handler — so the message name is stated once, in Java, and the
 * generated template is what carries it into the model.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface MessageTemplate {

    /** The name of the {@code bpmn:message}, the one thing a publisher and the engine have to agree on. */
    String name();

    /** Which message event this is. A start event needs no correlation key. */
    MessageElement element() default MessageElement.MESSAGE_START_EVENT;

    /**
     * An optional default for the correlation key the modeler fills in, for example {@code =applicationId}.
     *
     * <p>Unlike the message name this is not fixed: the correlation key is a FEEL expression over the process's
     * own variables, so the process owns it. The generated template insists that one exists and pre-fills this
     * value where given. A start event takes none — a message without a correlation key starts an instance.
     */
    String correlationKey() default "";
}
