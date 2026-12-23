/** Shared fixture handling: the fixtures are copied into a temporary directory so that write mode can run. */
import { cpSync, mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

export const FIXTURES = fileURLToPath(new URL('../fixtures/', import.meta.url));
/** The BPMN fixtures; their templates lie next to them in .camunda/element-templates, as in the recipe. */
export const BPMN = join(FIXTURES, 'bpmn');
export const TEMPLATES = join(BPMN, '.camunda', 'element-templates');

/** Runs the body with a fresh copy of the BPMN fixtures and their templates in a temporary directory. */
export async function withBpmnCopy(body: (bpmnDir: string) => Promise<void>): Promise<void> {
  const dir = mkdtempSync(join(tmpdir(), 'element-template-sync-'));
  try {
    cpSync(join(FIXTURES, 'bpmn'), dir, { recursive: true });
    await body(dir);
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
}
