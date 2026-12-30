package io.miragon.miravelo.templates.worker;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The BPMN elements a job worker can serve.
 *
 * <p>Camunda 8.10 accepts a {@code zeebe:taskDefinition} on exactly these six, which is what makes them reachable
 * for a worker. Everything else is served by the engine itself (a user task, the catch events) or needs an
 * inbound connector runtime, which the generated templates do not target.
 *
 * <p>Why not the SDK's {@code BpmnType}? It has no constant for a business rule task, although the engine accepts
 * a task definition on one. The element type of a template is a plain string, so this enum covers all six instead
 * of five.
 *
 * <p>Each one is applicable to its own type and, where the modeler can morph one into the other, to the
 * undecided {@code bpmn:Task} as well. Modelling therefore ends at the element type: the task may already be a
 * service task when the template is applied, or still be an abstract task.
 */
public enum WorkerElement {
    /** The default. Applies to a plain task, so the modeler morphs it into a service task. */
    SERVICE_TASK("ServiceTask", "bpmn:ServiceTask", true, null),
    SEND_TASK("SendTask", "bpmn:SendTask", true, null),
    SCRIPT_TASK("ScriptTask", "bpmn:ScriptTask", true, null),
    BUSINESS_RULE_TASK("BusinessRuleTask", "bpmn:BusinessRuleTask", true, null),
    MESSAGE_THROW_EVENT(
            "IntermediateThrowEvent", "bpmn:IntermediateThrowEvent", false, "bpmn:MessageEventDefinition"),
    MESSAGE_END_EVENT("MessageEndEvent", "bpmn:EndEvent", false, "bpmn:MessageEventDefinition");

    /** The undecided task an activity can still be morphed from. */
    private static final String UNDECIDED_TASK = "bpmn:Task";

    private final String shortId;
    private final String elementType;
    private final boolean activity;
    private final String eventDefinition;

    WorkerElement(
            final String shortId,
            final String elementType,
            final boolean activity,
            final String eventDefinition) {
        this.shortId = shortId;
        this.elementType = elementType;
        this.activity = activity;
        this.eventDefinition = eventDefinition;
    }

    /** Suffix for the template id and file name when a worker serves more than one element, as the SDK does it. */
    public String shortId() {
        return shortId;
    }

    /** The type the element is turned into when the template is applied. */
    public String elementType() {
        return elementType;
    }

    /**
     * The types the template may be applied to: its own, plus the undecided {@code bpmn:Task} for the activities
     * the modeler can morph. Its own type comes first so that an element that is already decided is covered.
     */
    public Set<String> appliesTo() {
        final Set<String> types = new LinkedHashSet<>();
        types.add(elementType);
        if (activity) {
            types.add(UNDECIDED_TASK);
        }
        return types;
    }

    /** Set for the message events, so the modeler knows which event definition to create; null otherwise. */
    public String eventDefinition() {
        return eventDefinition;
    }

    /** "MessageEndEvent" -> "Message End Event", for the template name of a multi-element worker. */
    public String label() {
        return shortId.replaceAll("([a-z0-9])([A-Z])", "$1 $2");
    }
}
