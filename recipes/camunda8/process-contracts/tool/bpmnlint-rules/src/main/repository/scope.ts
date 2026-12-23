/**
 * Shared setup of the rules that read other files of the recipe: the BPMN directory (rule option bpmnDir, default see locate.ts) and the
 * process registry over it, refreshed once per linted file.
 */
import { DEFAULT_BPMN_DIR, resolveRecipePath } from './locate';
import { getRegistry, type ProcessRegistry } from './registry';
import { is, Type } from '../model/moddle';
import type { ModdleElement, RuleConfig } from '../types';

export interface RuleScope {
  bpmnDir: string;
  registry: ProcessRegistry;
  /** Refresh the registry once per linted file (bpmnlint visits the definitions first). */
  refresh(node: ModdleElement): void;
}

export function createScope(config: RuleConfig | undefined): RuleScope {
  const bpmnDir = resolveRecipePath(
    typeof config?.bpmnDir === 'string' ? config.bpmnDir : undefined,
    DEFAULT_BPMN_DIR
  );
  const registry = getRegistry(bpmnDir);

  return {
    bpmnDir,
    registry,
    refresh(node) {
      // The definitions are the first visited node and the same object for all rules.
      if (is(node, Type.Definitions)) {
        registry.refreshFor(node);
      } else {
        registry.ensureLoaded();
      }
    }
  };
}
