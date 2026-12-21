/**
 * Analysis of the Camunda forms (.form files next to the BPMN files).
 *
 * A user task with zeebe:formDefinition formId="..." exchanges variables with its form in both directions:
 *   - writes: on completion all field keys (groups and dynamic lists as their path; the fields below are nested)
 *   - reads:  readonly fields display process variables; hide conditions, valuesExpression, default/label/text
 *             expressions with "=" prefix and {{ ... }} placeholders in texts access field values and process
 *             variables (feelin, see skill c8-forms)
 */
import { createFileCache, type InvalidFile } from '../files/file-cache';
import {
  field,
  objectField,
  objectsField,
  parseJson,
  stringField,
  type JsonObject,
  type JsonValue
} from '../files/json';
import { listFiles } from '../files/list-files';
import { isFeelExpression } from '../feel/analyze';

/**
 * A read access of the form: FEEL expression (with "=") and location. kind "variable": a readonly field displays a
 * process variable, its own field name does not count as form-local. kind "expression": an expression that may see
 * field values and process variables.
 */
export interface FormRead {
  kind: 'variable' | 'expression';
  label: string;
  expression: string;
}

export interface FormAnalysis {
  id: string;
  /**
   * Process variables written by the form: editable top-level field keys and paths of groups/lists. Readonly fields
   * do not count, they only return the displayed value and are no data source.
   */
  written: string[];
  /** All keys and paths, including nested ones: names visible inside the form. */
  fieldNames: string[];
  reads: FormRead[];
}

export interface FormCatalog {
  byId: Map<string, FormAnalysis>;
  /** Form files that are not valid JSON or have no id. */
  invalid: InvalidFile[];
}

/** Component attributes that may hold a FEEL expression or a {{ }} template. */
const TEXT_ATTRIBUTES = ['label', 'description', 'text'] as const;
/** Component attributes that may hold a FEEL expression only. */
const EXPRESSION_ATTRIBUTES = ['readonly', 'disabled', 'valuesExpression', 'defaultValue'] as const;

function feelExpression(value: JsonValue | undefined): string | undefined {
  return typeof value === 'string' && isFeelExpression(value) ? value : undefined;
}

function isReadonly(value: JsonValue | undefined): boolean {
  return value === true || value === 'on';
}

/** {{ ... }} placeholders (feelers templating) as FEEL expressions. */
function templateExpressions(text: string): string[] {
  return [...text.matchAll(/\{\{([^}]+)}}/g)].map((match) => '=' + (match[1] ?? '').trim());
}

function nonEmptyString(value: JsonValue | undefined): string | undefined {
  return typeof value === 'string' && value !== '' ? value : undefined;
}

/** The reads of one component (not of its children). */
function collectReads(component: JsonObject, where: string, reads: FormRead[]): void {
  const read = (label: string, expression: string | undefined, kind: FormRead['kind'] = 'expression'): void => {
    if (expression !== undefined) {
      reads.push({ kind, label: `${label} ${where}`, expression });
    }
  };
  const key = nonEmptyString(component['key']);
  if (key && isReadonly(component['readonly'])) {
    read('readonly field', '=' + key, 'variable');
  }
  for (const attribute of EXPRESSION_ATTRIBUTES) {
    read(`${attribute} of`, feelExpression(component[attribute]));
  }
  read('hide of', feelExpression(field(objectField(component, 'conditional'), 'hide')));
  for (const attribute of TEXT_ATTRIBUTES) {
    const value = component[attribute];
    if (feelExpression(value) !== undefined) {
      read(`${attribute} of`, feelExpression(value));
    } else if (typeof value === 'string') {
      for (const expression of templateExpressions(value)) {
        read(`${attribute} template of`, expression);
      }
    }
  }
  const validate = objectField(component, 'validate');
  read('validationExpression of', feelExpression(field(validate, 'validationExpression')));
  for (const bound of [field(validate, 'min'), field(validate, 'max')]) {
    read('validation bound of', feelExpression(bound));
  }
}

/** The names a component binds (key and/or path); top-level editable ones are process variables. */
function collectNames(component: JsonObject, topLevel: boolean, analysis: FormAnalysis): void {
  const own = [component['key'], component['path']].map(nonEmptyString).filter((name) => name !== undefined);
  analysis.fieldNames.push(...own);
  if (topLevel && !isReadonly(component['readonly'])) {
    analysis.written.push(...own);
  }
}

function analyzeComponents(components: JsonObject[], topLevel: boolean, analysis: FormAnalysis): void {
  for (const component of components) {
    const key = nonEmptyString(component['key']);
    const path = nonEmptyString(component['path']);
    const where = key ?? path ?? stringField(component, 'type') ?? 'component';
    collectNames(component, topLevel, analysis);
    collectReads(component, where, analysis.reads);
    // Below a group or list (path) keys are nested, not process variables of their own.
    analyzeComponents(objectsField(component, 'components'), topLevel && !path, analysis);
  }
}

const cache = createFileCache<FormAnalysis>((text, file) => {
  const document = parseJson(text);
  const id = stringField(document, 'id');
  if (id === undefined) {
    throw new Error(`Form ${file} has no id`);
  }
  const analysis: FormAnalysis = { id, written: [], fieldNames: [], reads: [] };
  analyzeComponents(objectsField(document, 'components'), true, analysis);
  return analysis;
});

/** All forms below the BPMN directory, read through the file cache. */
export function formCatalog(bpmnDir: string): FormCatalog {
  const byId = new Map<string, FormAnalysis>();
  const invalid: InvalidFile[] = [];
  for (const file of listFiles(bpmnDir, '.form')) {
    const entry = cache.get(file);
    if (entry.status === 'invalid') {
      invalid.push({ file, reason: entry.reason });
    } else if (entry.status === 'ok' && !byId.has(entry.value.id)) {
      byId.set(entry.value.id, entry.value);
    }
  }
  return { byId, invalid };
}
