/**
 * Resolves the paths of the recipe for cross-file checks.
 *
 * bpmnlint passes a rule neither the path of the linted file nor the working directory; in the modeler
 * (extension host) process.cwd() is not the recipe either. The plugin lives inside the recipe (tool/bpmnlint-rules,
 * linked into the recipe's node_modules as an npm workspace, which Node resolves to the real path), so the recipe
 * root is found by walking up from the plugin directory to the recipe's .bpmnlintrc.
 */
import { existsSync } from 'node:fs';
import { dirname, isAbsolute, join, resolve } from 'node:path';

const RECIPE_MARKER = '.bpmnlintrc';
export const DEFAULT_BPMN_DIR = join('example', 'bike-leasing', 'src', 'main', 'resources', 'bpmn');

/** Recipe root: the nearest parent directory containing a .bpmnlintrc, otherwise undefined. */
function findRecipeRoot(from: string = __dirname): string | undefined {
  let current = resolve(from);
  for (;;) {
    if (existsSync(join(current, RECIPE_MARKER))) {
      return current;
    }
    const parent = dirname(current);
    if (parent === current) {
      return undefined;
    }
    current = parent;
  }
}

/** A configured path (absolute or relative to the recipe root), or the default relative to the root. */
export function resolveRecipePath(configured: string | undefined, defaultPath: string): string {
  const root = findRecipeRoot() ?? process.cwd();
  if (configured && configured.trim() !== '') {
    return isAbsolute(configured) ? configured : resolve(root, configured);
  }
  return resolve(root, defaultPath);
}
