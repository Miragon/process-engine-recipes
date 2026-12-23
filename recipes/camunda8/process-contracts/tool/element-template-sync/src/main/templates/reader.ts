/**
 * The element templates: id, version, the hidden properties with their bindings and the default error expression,
 * read from the JSON files in the `.camunda/element-templates` folders next to the models.
 */
import { readFileSync } from 'node:fs';

import { SyncError } from '../utils/errors.ts';
import { filesWithExtension, templateDirs } from '../utils/files.ts';

/** Binding types the sync knows how to apply (templates/apply.ts has one applier per type). */
export const BINDING_TYPES = ['zeebe:input', 'zeebe:taskDefinition', 'zeebe:taskHeader'] as const;

export type BindingType = (typeof BINDING_TYPES)[number];

function isBindingType(value: string): value is BindingType {
  return BINDING_TYPES.some((type) => type === value);
}

/** A hidden property: the value the template dictates and where it goes. */
export interface HiddenProperty {
  value: string;
  binding: { type: BindingType; name?: string; property?: string; key?: string };
}

/** The task header of a REST task that maps error responses to BPMN errors. */
export const ERROR_EXPRESSION_HEADER = 'errorExpression';

export interface Template {
  id: string;
  version: number;
  hiddenProperties: HiddenProperty[];
  /** The default of the editable error expression; put on a task that has none, never over an existing one. */
  errorExpressionDefault: string | undefined;
  file: string;
}

type JsonValue = string | number | boolean | null | JsonValue[] | { [key: string]: JsonValue };

function isObject(value: JsonValue | undefined): value is { [key: string]: JsonValue } {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function stringOf(value: JsonValue | undefined): string | undefined {
  return typeof value === 'string' ? value : undefined;
}

// JSON.parse returns any; bound to the typed signature so that the any stays out of the template reading.
const parseJson: (text: string) => JsonValue = JSON.parse;

function parseDocument(file: string): { [key: string]: JsonValue } {
  let document: JsonValue;
  try {
    document = parseJson(readFileSync(file, 'utf8'));
  } catch (error) {
    throw new SyncError(`${file} is not valid JSON: ${error instanceof Error ? error.message : String(error)}`);
  }
  if (!isObject(document)) {
    throw new SyncError(`${file} is not a template object`);
  }
  return document;
}

/** The hidden property with its binding; a binding the sync cannot apply is rejected when the template is read. */
function hiddenProperty(property: { [key: string]: JsonValue }, file: string): HiddenProperty {
  const binding = property['binding'];
  const bindingType = stringOf(isObject(binding) ? binding['type'] : undefined);
  if (!isObject(binding) || bindingType === undefined) {
    throw new SyncError(`${file}: a hidden property has no binding type`);
  }
  if (!isBindingType(bindingType)) {
    throw new SyncError(
      `${file}: hidden property with unsupported binding type ${bindingType} (supported: ${BINDING_TYPES.join(', ')})`
    );
  }
  return {
    value: stringOf(property['value']) ?? '',
    binding: {
      type: bindingType,
      name: stringOf(binding['name']),
      property: stringOf(binding['property']),
      key: stringOf(binding['key'])
    }
  };
}

/** The value of the visible errorExpression task header, if the template gives it a default. */
function errorExpressionDefault(properties: { [key: string]: JsonValue }[]): string | undefined {
  const property = properties.find((candidate) => {
    const binding = candidate['binding'];
    return (
      candidate['type'] !== 'Hidden' &&
      isObject(binding) &&
      binding['type'] === 'zeebe:taskHeader' &&
      binding['key'] === ERROR_EXPRESSION_HEADER
    );
  });
  const value = stringOf(property?.['value']);
  return value === undefined || value.trim() === '' ? undefined : value;
}

/** The template of one file; throws a SyncError naming the file for anything that is not a usable template. */
export function readTemplate(file: string): Template {
  const document = parseDocument(file);
  const id = stringOf(document['id']);
  const version = document['version'];
  if (id === undefined || typeof version !== 'number') {
    throw new SyncError(`${file} has no string "id" and numeric "version"`);
  }
  const documentProperties = document['properties'];
  const properties = (Array.isArray(documentProperties) ? documentProperties : []).filter(isObject);
  const hiddenProperties = properties
    .filter((property) => property['type'] === 'Hidden')
    .map((property) => hiddenProperty(property, file));
  return { id, version, hiddenProperties, errorExpressionDefault: errorExpressionDefault(properties), file };
}

/**
 * All templates of every `.camunda/element-templates` folder below the BPMN directory, by id; a duplicate id is an
 * error, the sync could not pick one.
 */
export function loadTemplates(bpmnDir: string): Map<string, Template> {
  const templates = new Map<string, Template>();
  for (const file of templateDirs(bpmnDir).flatMap((dir) => filesWithExtension(dir, '.json'))) {
    const template = readTemplate(file);
    const existing = templates.get(template.id);
    if (existing) {
      throw new SyncError(`Template id "${template.id}" is defined twice: ${existing.file} and ${file}`);
    }
    templates.set(template.id, template);
  }
  return templates;
}
