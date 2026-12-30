/**
 * Checks the response accesses of a REST connector task against the response contract of its element template.
 *
 * The generated REST templates carry the resolved response schemas of their operation (x-response-schema, see
 * schema/response-schema.ts); the rule reads the template applied to the task (zeebe:modelerTemplate), never the
 * OpenAPI spec. Every path response.body.<...> in the resultExpression must exist in one of the success schemas;
 * error.variables.response.body.<...> in the errorExpression is checked against the error schemas (when the spec
 * documents one). Reported are unknown fields, field access on scalars, list access on non-lists, body access for
 * operations without a documented response body, REST tasks without a template, unknown or duplicate template ids
 * and templates without or with a malformed response contract.
 *
 * Option: bpmnDir (root of the BPMN files and of .camunda/element-templates).
 */
import { relative } from 'node:path';

import {
  BODY_FIELD,
  ContextRoot,
  ERROR_FIELDS,
  Header,
  isRestTask,
  RESPONSE_FIELDS,
  VARIABLES_FIELD
} from '../model/connector';
import { modelerTemplate } from '../model/moddle';
import { defineScopedRule, elementId } from './define-rule';
import { analyzeFeel, type FeelPath } from '../feel/analyze';
import { taskHeader } from '../model/mappings';
import { templateCatalog, type TemplateCatalog } from '../repository/templates';
import { checkPath, RESPONSE_SCHEMA_KEY, type ResponseContract, type ResponseSchema } from '../schema/response-schema';
import type { ModdleElement, Reporter } from '../types';

const NO_TEMPLATE = 'REST task has no element template. Apply the generated template of the operation in the modeler.';
const REGENERATE_HINT =
  'Regenerate the element templates: ./mvnw -B verify in the recipe root.';

function formatPath(root: string, steps: string[]): string {
  return steps.reduce((text, step) => (step.startsWith('[') ? `${text}${step}` : `${text}.${step}`), root);
}

/**
 * Checks the steps behind "...body" against the schemas; one matching schema is enough. Without a schema: for
 * result responses a body access is an error (e.g. only 204 or no 2xx documented), for error responses the body is
 * simply undocumented and cannot be checked.
 */
function checkBody(schemas: ResponseSchema[], steps: string[], undocumentedIsError: boolean): string | undefined {
  if (schemas.length === 0) {
    return steps.length > 0 && undocumentedIsError ? 'the operation documents no response body' : undefined;
  }
  let failure: string | undefined;
  for (const schema of schemas) {
    const result = checkPath(schema, steps);
    if (result.ok) {
      return undefined;
    }
    const known = result.known.length > 0 ? ` (known fields: ${result.known.join(', ')})` : '';
    failure = failure ?? `${result.at} ${result.reason}${known}`;
  }
  return failure;
}

/** Reports the failures of the paths of one task header against the contract of the template. */
class ContractCheck {
  constructor(
    private readonly node: ModdleElement,
    private readonly templateId: string,
    private readonly contract: ResponseContract,
    private readonly reporter: Reporter
  ) {}

  private report(label: string, path: FeelPath, failure: string | undefined): void {
    if (failure) {
      this.reporter.report(
        elementId(this.node),
        `${label} reads ${formatPath(path.root, path.steps)}: ${failure} (${this.templateId}).`
      );
    }
  }

  /** resultExpression: response.body.<...> against the success schemas. */
  checkResultExpression(): void {
    for (const path of analyzeFeel(taskHeader(this.node, Header.ResultExpression)).paths) {
      const [field, ...rest] = path.steps;
      if (path.root !== ContextRoot.Response || field === undefined) {
        continue;
      }
      if (!RESPONSE_FIELDS.includes(field)) {
        const known = RESPONSE_FIELDS.join(', ');
        this.report(
          Header.ResultExpression,
          path,
          `the connector response has no field "${field}" (known fields: ${known})`
        );
      } else if (field === BODY_FIELD) {
        this.report(Header.ResultExpression, path, checkBody(this.contract.success, rest, true));
      }
    }
  }

  /** errorExpression: error.variables.response.body.<...> against the error schemas. */
  checkErrorExpression(): void {
    for (const path of analyzeFeel(taskHeader(this.node, Header.ErrorExpression)).paths) {
      if (path.root !== ContextRoot.Error) {
        continue;
      }
      const [field, variable, responseField, ...rest] = path.steps;
      if (field !== undefined && !ERROR_FIELDS.includes(field)) {
        const known = ERROR_FIELDS.join(', ');
        this.report(
          Header.ErrorExpression,
          path,
          `the connector error has no field "${field}" (known fields: ${known})`
        );
      } else if (field === VARIABLES_FIELD && variable === ContextRoot.Response && responseField === BODY_FIELD) {
        this.report(Header.ErrorExpression, path, checkBody(this.contract.error, rest, false));
      }
    }
  }
}

/** " Unreadable template file(s): ..." when some template files are not valid JSON, otherwise empty. */
function unreadableFiles(catalog: TemplateCatalog, bpmnDir: string): string {
  if (catalog.invalid.length === 0) {
    return '';
  }
  const files = catalog.invalid.map(({ file, reason }) => `${relative(bpmnDir, file)} (${reason})`);
  return ` Unreadable template file(s): ${files.join('; ')}.`;
}

/** The contract of the applied template, or the reason why there is none. */
function contractOf(templateId: string, catalog: TemplateCatalog, bpmnDir: string): ResponseContract | string {
  if (!catalog.has(templateId)) {
    return `Element template "${templateId}" not found.${unreadableFiles(catalog, bpmnDir)} ${REGENERATE_HINT}`;
  }
  const files = catalog.files(templateId);
  if (files.length > 1) {
    const names = files.map((file) => relative(bpmnDir, file)).join(', ');
    return `Element template id "${templateId}" is defined by several files: ${names}. Keep one of them.`;
  }
  const contract = catalog.responseContract(templateId);
  switch (contract.status) {
    case 'ok':
      return contract.value;
    case 'missing':
      return `Element template "${templateId}" carries no ${RESPONSE_SCHEMA_KEY}. ${REGENERATE_HINT}`;
    case 'invalid':
      return `Element template "${templateId}" carries a malformed ${RESPONSE_SCHEMA_KEY} (${contract.reason}). ${REGENERATE_HINT}`;
  }
}

const rule = defineScopedRule((node, reporter, scope) => {
  if (!isRestTask(node)) {
    return;
  }
  const templateId = modelerTemplate(node);
  if (!templateId) {
    reporter.report(elementId(node), NO_TEMPLATE);
    return;
  }
  const contract = contractOf(templateId, templateCatalog(scope.bpmnDir), scope.bpmnDir);
  if (typeof contract === 'string') {
    reporter.report(elementId(node), contract);
    return;
  }
  const check = new ContractCheck(node, templateId, contract, reporter);
  check.checkResultExpression();
  check.checkErrorExpression();
});

export = rule;
