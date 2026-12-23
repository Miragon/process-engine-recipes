package io.miragon.miravelo.templates.worker;

/**
 * The message events a template can configure with what plain Zeebe honours.
 *
 * <p>A message event has no job and no worker. What it does have are two things the **engine itself** evaluates:
 * the name of its {@code bpmn:message}, which a published message is matched against, and the
 * {@code zeebe:subscription} correlation key, a FEEL expression the engine evaluates against the instance's
 * variables. Both are bindable from an element template, so a template can fix them without any connector
 * runtime in sight.
 *
 * <p>A message start event needs no correlation key: a message without one starts a new instance.
 */
public enum MessageElement {
    MESSAGE_START_EVENT("MessageStartEvent", "bpmn:StartEvent", false),
    MESSAGE_CATCH_EVENT("IntermediateCatchEvent", "bpmn:IntermediateCatchEvent", true),
    MESSAGE_BOUNDARY_EVENT("BoundaryEvent", "bpmn:BoundaryEvent", true);

    private static final String MESSAGE_EVENT_DEFINITION = "bpmn:MessageEventDefinition";

    private final String shortId;
    private final String elementType;
    private final boolean correlationKeyRequired;

    MessageElement(final String shortId, final String elementType, final boolean correlationKeyRequired) {
        this.shortId = shortId;
        this.elementType = elementType;
        this.correlationKeyRequired = correlationKeyRequired;
    }

    public String shortId() {
        return shortId;
    }

    public String elementType() {
        return elementType;
    }

    /** A message event template is applied to an event of its own kind. */
    public String appliesTo() {
        return elementType;
    }

    public String eventDefinition() {
        return MESSAGE_EVENT_DEFINITION;
    }

    /** True for the events that correlate to a running instance; false for a start event. */
    public boolean correlationKeyRequired() {
        return correlationKeyRequired;
    }

    /** "MessageStartEvent" -> "Message Start Event". */
    public String label() {
        return shortId.replaceAll("([a-z0-9])([A-Z])", "$1 $2");
    }
}
