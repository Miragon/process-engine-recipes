/** The shape of a bpmnlint rule as this plugin implements it. */
import type { ModdleElement } from './moddle';

/** bpmnlint reporter: records a finding for an element. */
export interface Reporter {
  report(id: string, message: string): void;
}

export type RuleCheck = (node: ModdleElement, reporter: Reporter) => void;

export interface RuleImplementation {
  check: RuleCheck;
}

/** A rule option value as .bpmnlintrc can express it. */
export type RuleOptionValue = string | number | boolean | null | undefined;

/** Rule options from .bpmnlintrc, e.g. ["error", { "bpmnDir": "..." }]; passed to the rule factory unchanged. */
export type RuleConfig = Record<string, RuleOptionValue>;

/** Rule factory, as bpmnlint requires it. */
export type Rule = (config?: RuleConfig) => RuleImplementation;
