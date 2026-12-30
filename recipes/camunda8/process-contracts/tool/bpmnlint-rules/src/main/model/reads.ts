/**
 * Written variables and FEEL read sites of the process being linted: every place the engine, the connector runtime
 * or a form evaluates an expression, together with the names that are visible there locally.
 */
import { CONNECTOR_LOCALS, Header } from './connector';
import { contextKeys, isFeelExpression } from '../feel/analyze';
import { formCatalog, type FormAnalysis, type FormCatalog } from '../repository/forms';
import { inputMappings, outputMappings, properties, taskHeaders, type KeyValue } from './mappings';
import { allFlowElements } from './signature';
import { templateCatalog } from '../repository/templates';
import { eventDefinitions, extension, getElement, getString, is, modelerTemplate, Type } from './moddle';
import type { ModdleElement } from '../types';

/** A FEEL expression found in an element. */
export interface ExpressionSite {
  /** Short label for messages, e.g. "input bikeId". */
  label: string;
  expression: string;
  /** Names visible at this site in addition to the process scope. */
  locals: ReadonlySet<string>;
}

// Implicit variables of the engine inside a multi-instance activity.
const MULTI_INSTANCE_LOCALS = [
  'loopCounter',
  'numberOfInstances',
  'numberOfActiveInstances',
  'numberOfCompletedInstances',
  'numberOfTerminatedInstances'
] as const;

const ASSIGNMENT_ATTRIBUTES = ['assignee', 'candidateGroups', 'candidateUsers'] as const;
const SCHEDULE_ATTRIBUTES = ['dueDate', 'followUpDate'] as const;
const TIMER_ATTRIBUTES = ['timeDuration', 'timeCycle', 'timeDate'] as const;

/** Result variables from resultVariable / resultExpression (task header or property). */
function resultVariableNames(entries: KeyValue[]): string[] {
  const names: string[] = [];
  for (const entry of entries) {
    if (entry.key === Header.ResultVariable && entry.value.trim() !== '') {
      names.push(entry.value.trim());
    }
    if (entry.key === Header.ResultExpression) {
      names.push(...contextKeys(entry.value));
    }
  }
  return names;
}

function loopCharacteristics(node: ModdleElement): ModdleElement | undefined {
  return extension(getElement(node, 'loopCharacteristics'), Type.LoopCharacteristics);
}

/** The static form id of a user task; a FEEL expression cannot be resolved to a file. */
function staticFormId(node: ModdleElement): string | undefined {
  const formId = getString(extension(node, Type.FormDefinition), 'formId');
  return formId && !isFeelExpression(formId) ? formId : undefined;
}

/**
 * All variables written in the process (process scope, no flow order): start outputs, output mappings, connector
 * results, script and decision results, multi-instance output collections, form fields.
 */
export function writtenVariables(process: ModdleElement, bpmnDir: string): Set<string> {
  const forms = formCatalog(bpmnDir);
  const written = new Set<string>();
  for (const element of allFlowElements(process)) {
    for (const name of elementWrites(element, forms)) {
      written.add(name);
    }
  }
  return written;
}

/** The variables one element writes: mappings, results, output collection, form fields. */
function elementWrites(element: ModdleElement, forms: FormCatalog): string[] {
  const names = [
    ...outputMappings(element).keys(),
    ...resultVariableNames(taskHeaders(element)),
    ...resultVariableNames(properties(element)),
    ...[Type.Script, Type.CalledDecision].map((type) => getString(extension(element, type), 'resultVariable')),
    getString(loopCharacteristics(element), 'outputCollection')
  ];
  const formId = staticFormId(element);
  if (formId) {
    names.push(...(forms.byId.get(formId)?.written ?? []));
  }
  return names.filter((name): name is string => name !== undefined && name !== '');
}

/** Body of a bpmn:FormalExpression. */
function bodyOf(expression: ModdleElement | undefined): string | undefined {
  return getString(expression, 'body');
}

/** Collects the FEEL sites of one element; static text (no "=" prefix) is not a site. */
class SiteCollector {
  readonly sites: ExpressionSite[] = [];

  add(label: string, expression: string | undefined, locals: ReadonlySet<string>): void {
    if (expression !== undefined && isFeelExpression(expression)) {
      this.sites.push({ label, expression, locals });
    }
  }
}

/** Names visible in every expression of the element: own inputs, template inputs, multi-instance names. */
function localNames(node: ModdleElement, bpmnDir: string): Set<string> {
  const locals = new Set<string>(inputMappings(node).keys());
  // Optional template fields without binding are read by hidden template expressions (-> null).
  const templateId = modelerTemplate(node);
  if (templateId) {
    for (const name of templateCatalog(bpmnDir).inputNames(templateId)) {
      locals.add(name);
    }
  }
  const loop = loopCharacteristics(node);
  if (loop) {
    for (const name of MULTI_INSTANCE_LOCALS) {
      locals.add(name);
    }
    // Only inputElement binds a name; outputElement is an expression (see loopSites).
    const inputElement = getString(loop, 'inputElement');
    if (inputElement) {
      locals.add(inputElement);
    }
  }
  return locals;
}

function mappingSites(node: ModdleElement, sites: SiteCollector, locals: Set<string>): void {
  const connectorLocals = new Set<string>([...locals, ...CONNECTOR_LOCALS]);
  for (const [target, source] of inputMappings(node)) {
    sites.add(`input ${target}`, source, locals);
  }
  // Output mappings of a call activity are evaluated in the child's scope: call-activity-matches-signature checks them.
  if (!is(node, Type.CallActivity)) {
    for (const [target, source] of outputMappings(node)) {
      sites.add(`output ${target}`, source, connectorLocals);
    }
  }
  for (const header of taskHeaders(node)) {
    sites.add(`header ${header.key}`, header.value, connectorLocals);
  }
  for (const property of properties(node)) {
    sites.add(`property ${property.key}`, property.value, connectorLocals);
  }
}

function taskDefinitionSites(node: ModdleElement, sites: SiteCollector, locals: Set<string>): void {
  const taskDefinition = extension(node, Type.TaskDefinition);
  sites.add('task type', getString(taskDefinition, 'type'), locals);
  sites.add('task retries', getString(taskDefinition, 'retries'), locals);
  sites.add('called process', getString(extension(node, Type.CalledElement), 'processId'), locals);
  sites.add('called decision', getString(extension(node, Type.CalledDecision), 'decisionId'), locals);
  sites.add('script', getString(extension(node, Type.Script), 'expression'), locals);
  sites.add('form', getString(extension(node, Type.FormDefinition), 'formId'), locals);
  sites.add('condition', bodyOf(getElement(node, 'conditionExpression')), locals);
}

function assignmentSites(node: ModdleElement, sites: SiteCollector, locals: Set<string>): void {
  const assignment = extension(node, Type.AssignmentDefinition);
  for (const attribute of ASSIGNMENT_ATTRIBUTES) {
    sites.add(attribute, getString(assignment, attribute), locals);
  }
  const schedule = extension(node, Type.TaskSchedule);
  for (const attribute of SCHEDULE_ATTRIBUTES) {
    sites.add(attribute, getString(schedule, attribute), locals);
  }
}

function loopSites(node: ModdleElement, sites: SiteCollector, locals: Set<string>): void {
  const loop = loopCharacteristics(node);
  if (!loop) {
    return;
  }
  sites.add('inputCollection', getString(loop, 'inputCollection'), locals);
  sites.add('outputElement', getString(loop, 'outputElement'), locals);
  sites.add('completionCondition', getString(loop, 'completionCondition'), locals);
}

/** Form of the user task: expressions see process variables and the form's own field values. */
function formSites(
  node: ModdleElement,
  sites: SiteCollector,
  locals: Set<string>,
  form: FormAnalysis | undefined
): void {
  if (!form) {
    return;
  }
  const formLocals = new Set<string>([...locals, ...form.fieldNames]);
  for (const read of form.reads) {
    sites.add(`form ${form.id}: ${read.label}`, read.expression, read.kind === 'variable' ? locals : formLocals);
  }
}

function timerSites(node: ModdleElement, sites: SiteCollector, locals: Set<string>): void {
  for (const definition of eventDefinitions(node)) {
    if (is(definition, Type.TimerEventDefinition)) {
      for (const attribute of TIMER_ATTRIBUTES) {
        sites.add(attribute, bodyOf(getElement(definition, attribute)), locals);
      }
    }
  }
}

/**
 * All FEEL sites of a flow element together with the locally visible names. bpmnDir is needed for the input
 * bindings of an applied element template and for the form of a user task.
 */
export function expressionSites(node: ModdleElement, bpmnDir: string): ExpressionSite[] {
  const sites = new SiteCollector();
  const locals = localNames(node, bpmnDir);
  mappingSites(node, sites, locals);
  taskDefinitionSites(node, sites, locals);
  assignmentSites(node, sites, locals);
  loopSites(node, sites, locals);
  const formId = staticFormId(node);
  formSites(node, sites, locals, formId ? formCatalog(bpmnDir).byId.get(formId) : undefined);
  timerSites(node, sites, locals);
  return sites.sites;
}

export interface ElementSite {
  elementId: string;
  site: ExpressionSite;
}

const NO_LOCALS: ReadonlySet<string> = new Set<string>();

/** The correlation key site of the message an element or event definition references, if it is an expression. */
function correlationSite(messageHolder: ModdleElement): ExpressionSite | undefined {
  const message = getElement(messageHolder, 'messageRef');
  if (!is(message, Type.Message)) {
    return undefined;
  }
  const correlationKey = getString(extension(message, Type.Subscription), 'correlationKey');
  if (correlationKey === undefined || !isFeelExpression(correlationKey)) {
    return undefined;
  }
  return {
    label: `correlationKey ${message?.name ?? message?.id ?? ''}`,
    expression: correlationKey,
    locals: NO_LOCALS
  };
}

/** Correlation keys of the messages referenced by elements of the process. */
export function messageCorrelationSites(process: ModdleElement): ElementSite[] {
  const result: ElementSite[] = [];
  for (const element of allFlowElements(process)) {
    for (const candidate of [element, ...eventDefinitions(element)]) {
      const site = correlationSite(candidate);
      if (site) {
        result.push({ elementId: element.id ?? '', site });
      }
    }
  }
  return result;
}
