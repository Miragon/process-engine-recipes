/** Shared bootstrapping of the rules that read other files of the repository (registry, forms, templates). */
import { createScope, type RuleScope } from '../repository/scope';
import type { ModdleElement, Reporter, Rule, RuleConfig } from '../types';

export type ScopedCheck = (
  node: ModdleElement,
  reporter: Reporter,
  scope: RuleScope,
  config: RuleConfig | undefined
) => void;

/** A rule whose scope (bpmnDir, registry) is created once per rule instance and refreshed once per linted file. */
export function defineScopedRule(check: ScopedCheck): Rule {
  return (config) => {
    const scope = createScope(config);
    return {
      check(node, reporter) {
        scope.refresh(node);
        check(node, reporter, scope, config);
      }
    };
  };
}

/** The id to report a finding on; bpmnlint accepts an empty id for elements without one. */
export function elementId(node: ModdleElement): string {
  return node.id ?? '';
}
