/**
 * Requires an executable process to declare its signature.
 *
 * Inputs:  every top-level start event carries a zeebe:ioMapping. Every output in it with identity (=name -> name)
 *          is an input; an empty ioMapping explicitly means "no inputs". Non-identity outputs (derived variables)
 *          may only reference declared inputs.
 * Outputs: output mappings at the top-level none end events. Declared is the union of all end event targets;
 *          every result end event must set every output (literal or identity =name -> name) so that the caller
 *          receives the same result set on every path. Error and terminate end events are exempt.
 *
 * Options: bpmnDir (see repository/scope).
 */
import { defineScopedRule, elementId } from './define-rule';
import { freeVariables, identityVariable } from '../feel/analyze';
import { outputMappings } from '../model/mappings';
import {
  declaredInputs,
  declaredOutputs,
  hasIoMapping,
  isExecutableProcess,
  resultEndEvents,
  startOutputs,
  topLevelStartEvents
} from '../model/signature';
import type { ModdleElement, Reporter } from '../types';

function checkStartEvent(startEvent: ModdleElement, inputs: ReadonlySet<string>, reporter: Reporter): void {
  const startEventId = elementId(startEvent);
  if (!hasIoMapping(startEvent)) {
    reporter.report(
      startEventId,
      'Start event declares no inputs. Add an output mapping per input (=name -> name) or an empty ioMapping for a process without inputs.'
    );
    return;
  }
  const seen = new Set<string>();
  for (const output of startOutputs(startEvent)) {
    const target = output.target ?? '';
    if (target === '') {
      continue;
    }
    if (seen.has(target)) {
      reporter.report(startEventId, `Input "${target}" is declared more than once.`);
    }
    seen.add(target);

    // A derived start variable may only read declared inputs.
    if (identityVariable(output.source) !== target) {
      const unknown = [...freeVariables(output.source)].filter((name) => !inputs.has(name));
      if (unknown.length > 0) {
        reporter.report(
          startEventId,
          `Derived start variable "${target}" reads undeclared input(s): ${unknown.join(', ')}.`
        );
      }
    }
  }
}

function checkEndEvents(process: ModdleElement, reporter: Reporter): void {
  const outputs = declaredOutputs(process);
  for (const endEvent of resultEndEvents(process)) {
    const set = outputMappings(endEvent);
    const missing = outputs.filter((name) => !set.has(name));
    if (missing.length > 0) {
      reporter.report(
        elementId(endEvent),
        `End event does not set output(s) declared at other end events: ${missing.join(', ')}. Every result end event must set every output.`
      );
    }
  }
}

const rule = defineScopedRule((node, reporter) => {
  if (!isExecutableProcess(node)) {
    return;
  }
  const inputs = new Set(declaredInputs(node));
  for (const startEvent of topLevelStartEvents(node)) {
    checkStartEvent(startEvent, inputs, reporter);
  }
  checkEndEvents(node, reporter);
});

export = rule;
