/**
 * The Camunda element templates, generated from the OpenAPI specs of the vendors (REST templates) and from the
 * annotated job workers (worker templates). They lie in .camunda/element-templates folders next to the models, where
 * the modeler finds them: the catalog reads every such folder in the BPMN directory and its subdirectories, each
 * with its subfolders. bpmnlint passes no file path, so a template counts for every model below the BPMN directory.
 *
 * A template is the contract between the model and what serves it: the element type it produces, the job type it
 * binds, the task headers it fixes, the inputs it declares and, for a REST template, the response contract
 * (x-response-schema) of its operation.
 *
 * Templates with optional properties (optional: true) omit the zeebe:input binding when the field stays empty.
 * Hidden template expressions (for example the request body of the REST templates) still reference those fields;
 * at runtime they evaluate to null. For the read analysis all input names of a template therefore count as locally
 * known.
 */
import { join, sep } from 'node:path';

import { createFileCache, type CacheEntry, type InvalidFile } from '../files/file-cache';
import {
  field,
  isJsonArray,
  objectField,
  objectsField,
  parseJson,
  stringField,
  type JsonObject,
  type JsonValue
} from '../files/json';
import { isDirectory, listDirectories, listFiles } from '../files/list-files';
import { parseContract, type ResponseContract } from '../schema/response-schema';

const CONFIG_DIR = '.camunda';
const TEMPLATES_DIR = 'element-templates';
const INPUT_BINDING = 'zeebe:input';
const HEADER_BINDING = 'zeebe:taskHeader';
const TASK_DEFINITION_BINDING = 'zeebe:taskDefinition';
const MESSAGE_BINDING = 'bpmn:Message#property';
const SUBSCRIPTION_BINDING = 'bpmn:Message#zeebe:subscription#property';
const TASK_TYPE_PROPERTY = 'type';
const MESSAGE_NAME_PROPERTY = 'name';
const HIDDEN = 'Hidden';

export interface ElementTemplate {
  id: string | undefined;
  /** Version of the template; the element repeats it in zeebe:modelerTemplateVersion. */
  version: string | undefined;
  /** The BPMN types the template may be applied to. */
  appliesTo: Set<string>;
  /** The type an element is turned into when the template is applied. */
  elementType: string | undefined;
  /** The message name the template fixes, for a message event; undefined otherwise. */
  messageName: string | undefined;
  /** Whether the template declares a correlation key, i.e. the message has to correlate to an instance. */
  declaresCorrelationKey: boolean;
  /** The job type the template binds, i.e. the type of the worker or connector that serves the task. */
  jobType: string | undefined;
  /**
   * Task headers the template fixes, by key. Only a hidden property is fixed: a visible one (the retry backoff)
   * carries its value as a default the modeler may change.
   */
  fixedHeaders: Map<string, string>;
  /** Names of all zeebe:input bindings of the template. */
  inputNames: string[];
  /** The inputs a task must carry; an optional or hidden property is not required to be visible in the model. */
  requiredInputNames: string[];
  /** A malformed contract does not make the template unreadable: its inputs still count for the read analysis. */
  responseContract: CacheEntry<ResponseContract>;
}

export interface TemplateCatalog {
  /** Whether a template with this id exists. */
  has(templateId: string): boolean;
  /** The template with this id; with several files for one id, the first file wins. */
  get(templateId: string): ElementTemplate | undefined;
  /** Names of all zeebe:input bindings of the template (empty when unknown). */
  inputNames(templateId: string): string[];
  /** The response contract of the template: ok, missing (the template carries none) or invalid (malformed). */
  responseContract(templateId: string): CacheEntry<ResponseContract>;
  /** The files that define the template id; more than one is a conflict (the first file wins). */
  files(templateId: string): string[];
  /** Template files that are not valid JSON. */
  invalid: InvalidFile[];
}

function readContract(document: JsonValue): CacheEntry<ResponseContract> {
  try {
    const contract = parseContract(document);
    return contract ? { status: 'ok', value: contract } : { status: 'missing' };
  } catch (error) {
    return { status: 'invalid', reason: error instanceof Error ? error.message : String(error) };
  }
}

function readVersion(document: JsonValue): string | undefined {
  const version = field(document, 'version');
  return typeof version === 'number' ? String(version) : stringField(document, 'version');
}

function readAppliesTo(document: JsonValue): Set<string> {
  const appliesTo = field(document, 'appliesTo');
  const types = isJsonArray(appliesTo) ? appliesTo : [];
  return new Set(types.filter((type): type is string => typeof type === 'string'));
}

const cache = createFileCache<ElementTemplate>((text) => {
  const document = parseJson(text);
  const template: ElementTemplate = {
    id: stringField(document, 'id'),
    version: readVersion(document),
    appliesTo: readAppliesTo(document),
    elementType: stringField(objectField(document, 'elementType'), 'value'),
    messageName: undefined,
    declaresCorrelationKey: false,
    jobType: undefined,
    fixedHeaders: new Map(),
    inputNames: [],
    requiredInputNames: [],
    responseContract: readContract(document)
  };
  for (const property of objectsField(document, 'properties')) {
    collect(template, property);
  }
  return template;
});

/** One property of the template: the job type it binds, a task header it fixes, an input or a message binding. */
function collect(template: ElementTemplate, property: JsonObject): void {
  const binding = objectField(property, 'binding');
  switch (stringField(binding, 'type') ?? '') {
    case TASK_DEFINITION_BINDING:
      if (stringField(binding, 'property') === TASK_TYPE_PROPERTY) {
        template.jobType = stringField(property, 'value');
      }
      break;
    case HEADER_BINDING:
      collectHeader(template, property, binding);
      break;
    case INPUT_BINDING:
      collectInput(template, property, binding);
      break;
    case MESSAGE_BINDING:
      if (stringField(binding, 'name') === MESSAGE_NAME_PROPERTY) {
        template.messageName = stringField(property, 'value');
      }
      break;
    case SUBSCRIPTION_BINDING:
      template.declaresCorrelationKey = true;
      break;
    default:
      break;
  }
}

function collectHeader(template: ElementTemplate, property: JsonObject, binding: JsonObject | undefined): void {
  const key = stringField(binding, 'key');
  const value = stringField(property, 'value');
  if (key !== undefined && value !== undefined && isHidden(property)) {
    template.fixedHeaders.set(key, value);
  }
}

function collectInput(template: ElementTemplate, property: JsonObject, binding: JsonObject | undefined): void {
  const name = stringField(binding, 'name');
  if (name === undefined) {
    return;
  }
  template.inputNames.push(name);
  if (field(property, 'optional') !== true && !isHidden(property)) {
    template.requiredInputNames.push(name);
  }
}

function isHidden(property: JsonObject): boolean {
  return stringField(property, 'type') === HIDDEN;
}

/**
 * Every .camunda/element-templates folder in the BPMN directory and its subdirectories, nearest to the BPMN
 * directory first, so that with one id in several folders the template next to the top-level models wins.
 */
export function templateDirs(bpmnDir: string): string[] {
  return ['', ...listDirectories(bpmnDir)]
    .filter((dir) => !segments(dir).includes(CONFIG_DIR))
    .map((dir) => join(bpmnDir, dir, CONFIG_DIR, TEMPLATES_DIR))
    .filter(isDirectory)
    .sort((a, b) => segments(a).length - segments(b).length || a.localeCompare(b));
}

function segments(path: string): string[] {
  return path.split(sep).filter((segment) => segment !== '');
}

/** All element templates next to the models below the BPMN directory, read through the file cache. */
export function templateCatalog(bpmnDir: string): TemplateCatalog {
  const byId = new Map<string, ElementTemplate>();
  const filesById = new Map<string, string[]>();
  const invalid: InvalidFile[] = [];
  for (const file of templateDirs(bpmnDir).flatMap((dir) => listFiles(dir, '.json'))) {
    const entry = cache.get(file);
    if (entry.status === 'invalid') {
      invalid.push({ file, reason: entry.reason });
    } else if (entry.status === 'ok' && entry.value.id !== undefined) {
      const id = entry.value.id;
      filesById.set(id, [...(filesById.get(id) ?? []), file]);
      if (!byId.has(id)) {
        byId.set(id, entry.value);
      }
    }
  }
  return {
    has: (templateId) => byId.has(templateId),
    get: (templateId) => byId.get(templateId),
    inputNames: (templateId) => byId.get(templateId)?.inputNames ?? [],
    responseContract: (templateId) => byId.get(templateId)?.responseContract ?? { status: 'missing' },
    files: (templateId) => filesById.get(templateId) ?? [],
    invalid
  };
}
