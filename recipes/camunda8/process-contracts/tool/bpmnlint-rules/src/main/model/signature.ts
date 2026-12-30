/** The signature of the process being linted (declared inputs and outputs), read from its moddle. */
import { NON_RESULT_END_EVENT_DEFINITIONS } from './convention';
import { identityVariable } from '../feel/analyze';
import { outputMappings } from './mappings';
import { eventDefinitions, extension, getBoolean, getElements, getString, is, Type } from './moddle';
import type { ModdleElement } from '../types';

/** An output mapping entry of a start event. */
export interface StartOutput {
  source: string | undefined;
  target: string | undefined;
}

export function isExecutableProcess(node: ModdleElement): boolean {
  return is(node, Type.Process) && getBoolean(node, 'isExecutable') === true;
}

function flowElements(container: ModdleElement | undefined): ModdleElement[] {
  return getElements(container, 'flowElements');
}

/** Top-level start events of the process (not those of sub processes or event sub processes). */
export function topLevelStartEvents(process: ModdleElement): ModdleElement[] {
  return flowElements(process).filter((element) => is(element, Type.StartEvent));
}

/** All flow elements recursively, including the contents of sub processes. */
export function allFlowElements(container: ModdleElement): ModdleElement[] {
  const result: ModdleElement[] = [];
  const visit = (element: ModdleElement): void => {
    result.push(element);
    if (is(element, Type.SubProcess)) {
      flowElements(element).forEach(visit);
    }
  };
  flowElements(container).forEach(visit);
  return result;
}

/** Does the start event carry a zeebe:ioMapping (even an empty one)? */
export function hasIoMapping(startEvent: ModdleElement): boolean {
  return extension(startEvent, Type.IoMapping) !== undefined;
}

export function startOutputs(startEvent: ModdleElement): StartOutput[] {
  return getElements(extension(startEvent, Type.IoMapping), 'outputParameters').map((output) => ({
    source: getString(output, 'source'),
    target: getString(output, 'target')
  }));
}

/** Declared inputs: identity outputs of all top-level start events. */
export function declaredInputs(process: ModdleElement): string[] {
  const inputs = new Set<string>();
  for (const startEvent of topLevelStartEvents(process)) {
    for (const output of startOutputs(startEvent)) {
      if (output.target && identityVariable(output.source) === output.target) {
        inputs.add(output.target);
      }
    }
  }
  return [...inputs];
}

/** Top-level end events that deliver a result to the caller (no error or terminate end events). */
export function resultEndEvents(process: ModdleElement): ModdleElement[] {
  return flowElements(process).filter(
    (element) =>
      is(element, Type.EndEvent) &&
      !eventDefinitions(element).some((definition) =>
        NON_RESULT_END_EVENT_DEFINITIONS.some((type) => is(definition, type))
      )
  );
}

/** Declared outputs: union of the output targets of all result end events. */
export function declaredOutputs(process: ModdleElement): string[] {
  const outputs = new Set<string>();
  for (const endEvent of resultEndEvents(process)) {
    for (const target of outputMappings(endEvent).keys()) {
      outputs.add(target);
    }
  }
  return [...outputs];
}
