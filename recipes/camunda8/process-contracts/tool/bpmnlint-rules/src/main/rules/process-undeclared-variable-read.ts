/**
 * Reports FEEL expressions that read variables which are neither declared as input nor written anywhere in the
 * process: the "forgotten variable".
 *
 * Known per process: the declared inputs (start event outputs), all written variables (output mappings,
 * connector results, script and decision results, form fields, multi-instance collections) and per element the
 * local names (own inputs, input bindings of the applied element template, multi-instance elements,
 * response/error/request in connector headers and properties).
 *
 * A cluster secret (camunda.secrets.<name>, Camunda 8.10) is no process variable: the engine resolves it, so such a
 * read is never reported. Any other read of "camunda" is.
 *
 * The flow order is not checked: a variable counts as known as soon as it is written somewhere in the process.
 * Form and template files that cannot be read are reported once at the definitions: their contents would
 * otherwise be missing from the analysis silently.
 *
 * Options: bpmnDir (root of the BPMN and form files, see repository/locate).
 */
import { is, Type } from '../model/moddle';
import { defineScopedRule, elementId } from './define-rule';
import { analyzeFeel, type FeelAnalysis } from '../feel/analyze';
import { formCatalog } from '../repository/forms';
import { expressionSites, messageCorrelationSites, writtenVariables, type ExpressionSite } from '../model/reads';
import { allFlowElements, declaredInputs, isExecutableProcess } from '../model/signature';
import { templateCatalog } from '../repository/templates';
import type { ModdleElement, Reporter } from '../types';

function reportUnreadableFiles(definitions: ModdleElement, bpmnDir: string, reporter: Reporter): void {
  const unreadable = [...formCatalog(bpmnDir).invalid, ...templateCatalog(bpmnDir).invalid];
  for (const { file, reason } of unreadable) {
    reporter.report(elementId(definitions), `Cannot analyze ${file}: ${reason}.`);
  }
}

const SECRETS_ROOT = 'camunda';
const SECRETS_STEP = 'secrets';

/** The free variables of the expression without the root of cluster secret references. */
function readVariables(expression: string | undefined): string[] {
  const analysis: FeelAnalysis = analyzeFeel(expression);
  const readsOnlySecrets = analysis.paths
    .filter((path) => path.root === SECRETS_ROOT)
    .every((path) => path.steps[0] === SECRETS_STEP && path.steps.length > 1);
  return [...analysis.variables].filter((name) => name !== SECRETS_ROOT || !readsOnlySecrets);
}

function checkProcess(process: ModdleElement, bpmnDir: string, reporter: Reporter): void {
  const known = new Set<string>([...declaredInputs(process), ...writtenVariables(process, bpmnDir)]);

  const report = (id: string, site: ExpressionSite): void => {
    const unknown = readVariables(site.expression).filter((name) => !known.has(name) && !site.locals.has(name));
    if (unknown.length > 0) {
      reporter.report(
        id,
        `${site.label} reads undeclared variable(s): ${unknown.join(', ')}. Declare them as input or write them in this process.`
      );
    }
  };

  for (const element of allFlowElements(process)) {
    for (const site of expressionSites(element, bpmnDir)) {
      report(elementId(element), site);
    }
  }
  for (const { elementId: id, site } of messageCorrelationSites(process)) {
    report(id, site);
  }
}

const rule = defineScopedRule((node, reporter, scope) => {
  if (is(node, Type.Definitions)) {
    reportUnreadableFiles(node, scope.bpmnDir, reporter);
  } else if (isExecutableProcess(node)) {
    checkProcess(node, scope.bpmnDir, reporter);
  }
});

export = rule;
