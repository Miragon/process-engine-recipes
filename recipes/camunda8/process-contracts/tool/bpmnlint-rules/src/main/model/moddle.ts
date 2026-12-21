/**
 * Typed accessors for moddle elements. They narrow the dynamic property reads once so the rules stay free of
 * any/unknown/casts.
 */
import type { ModdleElement, ModdleProperty } from '../types';

/** Fully qualified moddle types used by the rules. */
export const Type = {
  Definitions: 'bpmn:Definitions',
  Process: 'bpmn:Process',
  SubProcess: 'bpmn:SubProcess',
  /** Everything a generated element template can be applied to. */
  Task: 'bpmn:Task',
  ServiceTask: 'bpmn:ServiceTask',
  SendTask: 'bpmn:SendTask',
  ScriptTask: 'bpmn:ScriptTask',
  BusinessRuleTask: 'bpmn:BusinessRuleTask',
  StartEvent: 'bpmn:StartEvent',
  EndEvent: 'bpmn:EndEvent',
  IntermediateThrowEvent: 'bpmn:IntermediateThrowEvent',
  IntermediateCatchEvent: 'bpmn:IntermediateCatchEvent',
  BoundaryEvent: 'bpmn:BoundaryEvent',
  CallActivity: 'bpmn:CallActivity',
  Message: 'bpmn:Message',
  ErrorEventDefinition: 'bpmn:ErrorEventDefinition',
  TerminateEventDefinition: 'bpmn:TerminateEventDefinition',
  TimerEventDefinition: 'bpmn:TimerEventDefinition',
  CalledElement: 'zeebe:CalledElement',
  CalledDecision: 'zeebe:CalledDecision',
  FormDefinition: 'zeebe:FormDefinition',
  IoMapping: 'zeebe:IoMapping',
  TaskDefinition: 'zeebe:TaskDefinition',
  TaskHeaders: 'zeebe:TaskHeaders',
  Script: 'zeebe:Script',
  Properties: 'zeebe:Properties',
  LoopCharacteristics: 'zeebe:LoopCharacteristics',
  AssignmentDefinition: 'zeebe:AssignmentDefinition',
  TaskSchedule: 'zeebe:TaskSchedule',
  Subscription: 'zeebe:Subscription'
} as const;

export type ModdleType = (typeof Type)[keyof typeof Type];

export function isModdleElement(value: ModdleProperty | undefined): value is ModdleElement {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

/** Is the element an instance of the type (including moddle inheritance)? */
export function is(element: ModdleElement | undefined, type: ModdleType): boolean {
  if (!element) {
    return false;
  }
  const instanceOf = element.$instanceOf;
  return typeof instanceOf === 'function' ? instanceOf.call(element, type) : element.$type === type;
}

export function getString(element: ModdleElement | undefined, property: string): string | undefined {
  const value = element?.[property];
  return typeof value === 'string' ? value : undefined;
}

/** The id of the element template applied in the modeler (zeebe:modelerTemplate). */
export function modelerTemplate(element: ModdleElement): string | undefined {
  return getString(element, 'modelerTemplate');
}

export function getBoolean(element: ModdleElement | undefined, property: string): boolean | undefined {
  const value = element?.[property];
  if (typeof value === 'boolean') {
    return value;
  }
  // Attributes the moddle does not know arrive as strings.
  if (value === 'true') {
    return true;
  }
  return value === 'false' ? false : undefined;
}

export function getElement(element: ModdleElement | undefined, property: string): ModdleElement | undefined {
  const value = element?.[property];
  return isModdleElement(value) ? value : undefined;
}

export function getElements(element: ModdleElement | undefined, property: string): ModdleElement[] {
  const value = element?.[property];
  return Array.isArray(value) ? value.filter(isModdleElement) : [];
}

/** All extension elements of the given type below <bpmn:extensionElements>. */
export function extensions(node: ModdleElement | undefined, type: ModdleType): ModdleElement[] {
  return getElements(node?.extensionElements, 'values').filter((value) => is(value, type));
}

export function extension(node: ModdleElement | undefined, type: ModdleType): ModdleElement | undefined {
  return extensions(node, type)[0];
}

export function eventDefinitions(event: ModdleElement | undefined): ModdleElement[] {
  return getElements(event, 'eventDefinitions');
}

export function hasEventDefinition(event: ModdleElement | undefined, type: ModdleType): boolean {
  return eventDefinitions(event).some((definition) => is(definition, type));
}

/** Boundary events attached to the activity (siblings in the same flow element container). */
export function attachedBoundaryEvents(activity: ModdleElement): ModdleElement[] {
  return getElements(activity.$parent, 'flowElements').filter(
    (candidate) => is(candidate, Type.BoundaryEvent) && getElement(candidate, 'attachedToRef') === activity
  );
}

/**
 * The version of the applied element template, as text. The Zeebe moddle declares
 * zeebe:modelerTemplateVersion as an Integer (zeebe.json), so the parsed value is a number and not the string
 * the XML carries.
 */
export function modelerTemplateVersion(element: ModdleElement): string | undefined {
  const value = element['modelerTemplateVersion'];
  return typeof value === 'number' || typeof value === 'string' ? String(value) : undefined;
}

/**
 * The BPMN type of the element, as the template's appliesTo and elementType name it. Moddle reports the concrete
 * type, so a service task is bpmn:ServiceTask and never bpmn:Task.
 */
export function bpmnType(element: ModdleElement): string {
  return element.$type;
}

/** The bpmn:Message an event refers to through its event definition, if it has one. */
export function messageOf(element: ModdleElement): ModdleElement | undefined {
  for (const definition of eventDefinitions(element)) {
    const message = getElement(definition, 'messageRef');
    if (message) {
      return message;
    }
  }
  return undefined;
}

/** The correlation key of a message, the FEEL expression the engine evaluates. */
export function correlationKey(message: ModdleElement | undefined): string | undefined {
  return getString(extension(message, Type.Subscription), 'correlationKey');
}
