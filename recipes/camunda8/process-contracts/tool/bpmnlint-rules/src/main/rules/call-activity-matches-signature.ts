/**
 * Compares a call activity with the signature of the called process.
 *
 * The child process is looked up by its processId in the process registry (all BPMN files below bpmnDir).
 * Reported are:
 *   - child process not found in the repository
 *   - missing inputs (the child declares them, the caller does not map them); only with
 *     propagateAllParentVariables="false", otherwise they arrive implicitly from the parent scope (which
 *     call-activity-isolated-variables reports)
 *   - undeclared inputs (the caller maps them, the child does not know them)
 *   - inputs with an empty source
 *   - output mappings whose source variables the child does not declare as outputs
 *
 * Child processes without signature are skipped: process-declares-signature demands the declaration in the child
 * file. Dynamic processId expressions cannot be checked statically and are ignored.
 *
 * Options: bpmnDir (root of the BPMN files, see repository/locate).
 */
import { extension, getBoolean, getString, is, Type } from '../model/moddle';
import { defineScopedRule, elementId } from './define-rule';
import { freeVariables, isFeelExpression } from '../feel/analyze';
import { inputMappings, outputMappings } from '../model/mappings';
import type { ProcessSignature } from '../repository/registry';
import type { ModdleElement, Reporter } from '../types';

function checkInputs(node: ModdleElement, child: ProcessSignature, isolated: boolean, reporter: Reporter): void {
  const inputs = inputMappings(node);
  const declaredInputs = new Set(child.inputs);

  const missing = isolated ? child.inputs.filter((name) => !inputs.has(name)) : [];
  if (missing.length > 0) {
    reporter.report(
      elementId(node),
      `Missing input(s) for "${child.processId}": ${missing.join(', ')}. Map every declared input (=null is allowed).`
    );
  }

  const unknown = [...inputs.keys()].filter((name) => !declaredInputs.has(name));
  if (unknown.length > 0) {
    reporter.report(elementId(node), `Input(s) not declared by "${child.processId}": ${unknown.join(', ')}.`);
  }

  const empty = [...inputs].filter(([, source]) => (source ?? '').trim() === '').map(([name]) => name);
  if (empty.length > 0) {
    reporter.report(elementId(node), `Input(s) with empty source: ${empty.join(', ')}.`);
  }
}

function checkOutputs(node: ModdleElement, child: ProcessSignature, reporter: Reporter): void {
  const declaredOutputs = new Set(child.outputs);
  const undeclaredOutputs = new Set<string>();
  for (const source of outputMappings(node).values()) {
    for (const name of freeVariables(source)) {
      if (!declaredOutputs.has(name)) {
        undeclaredOutputs.add(name);
      }
    }
  }
  if (undeclaredOutputs.size > 0) {
    reporter.report(
      elementId(node),
      `Output(s) not declared by "${child.processId}": ${[...undeclaredOutputs].join(', ')}.`
    );
  }
}

const rule = defineScopedRule((node, reporter, scope) => {
  if (!is(node, Type.CallActivity)) {
    return;
  }
  const calledElement = extension(node, Type.CalledElement);
  const processId = getString(calledElement, 'processId');
  if (!processId || isFeelExpression(processId)) {
    return;
  }

  const child = scope.registry.get(processId);
  if (!child) {
    reporter.report(elementId(node), `Called process "${processId}" was not found in the repository.`);
    return;
  }
  if (!child.hasSignature) {
    return;
  }
  const isolated = getBoolean(calledElement, 'propagateAllParentVariables') === false;
  checkInputs(node, child, isolated, reporter);
  checkOutputs(node, child, reporter);
});

export = rule;
