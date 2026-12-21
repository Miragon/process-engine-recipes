import type { Problem, Violation } from './client.ts';

/** Texts for the codes of a violation. Generic on purpose: the UI knows no form field, only which rule a value broke. */
const MESSAGES: Record<string, (params: Violation['params']) => string> = {
  required: () => 'a value is required.',
  minLength: (params) => `enter at least ${text(params['value'])} characters.`,
  maxLength: (params) => `enter at most ${text(params['value'])} characters.`,
  min: (params) => `the value must be at least ${text(params['value'])}.`,
  max: (params) => `the value must be at most ${text(params['value'])}.`,
  pattern: () => 'the value has the wrong format.',
  invalidOption: () => 'choose one of the offered options.',
  invalidType: () => 'the value has the wrong type.',
  hidden: () => 'this field is not shown, so it must stay empty.',
  unknown: () => 'the form has no such field.'
};

export function violationMessage(violation: Violation): string {
  const message = MESSAGES[violation.code] ?? (() => `the value was rejected (${violation.code}).`);
  return `${violation.field}: ${message(violation.params)}`;
}

/** The lines to show for a failed request: its detail, then one line per rejected value. */
export function problemMessages(problem: Problem | undefined, status: number): string[] {
  if (problem === undefined || typeof problem.detail !== 'string') {
    return [`The request failed with status ${String(status)}.`];
  }
  return [problem.detail, ...(problem.violations ?? []).map(violationMessage)];
}

function text(value: unknown): string {
  return typeof value === 'string' || typeof value === 'number' ? String(value) : JSON.stringify(value);
}
