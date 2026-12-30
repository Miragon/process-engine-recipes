/**
 * Shared setup of the rule tests. Runs as native TypeScript (Node type stripping): no require, only import. The
 * official bpmnlint test helpers are used:
 *   - createModdle parses the fixture XML with the Zeebe moddle, exactly like `npm run lint` (moddleExtensions
 *     in .bpmnlintrc) and the modeler.
 *   - testRule runs one rule only (no noise from bpmnlint:recommended such as no-bpmndi).
 */
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

import { createModdle } from 'bpmnlint/lib/testers/helper.js';
import testRule from 'bpmnlint/lib/test-rule.js';
import zeebe from 'zeebe-bpmn-moddle/resources/zeebe.json' with { type: 'json' };

import type { Rule } from '../../../lib/types';

export type RuleConfig = Record<string, string>;

/** Fixtures of the signature rules (registry, forms, templates). */
export const REPOSITORY_FIXTURES = fileURLToPath(new URL('../fixtures/repository/', import.meta.url));
/** Fixtures of the REST rules: generated REST templates with their response contract. */
export const REST_FIXTURES = fileURLToPath(new URL('../fixtures/rest-repository/', import.meta.url));
/** Fixtures of element-template-applied: a worker template and a message template. */
export const WORKER_FIXTURES = fileURLToPath(new URL('../fixtures/worker-repository/', import.meta.url));
/** Good/bad pairs of the contract checks (README: typing and contracts). */
export const CONTRACT_FIXTURES = fileURLToPath(new URL('../fixtures/contracts/', import.meta.url));

/** A fixture file below test/, by its path relative to test/. */
export function fixture(relativePath: string): string {
  return readFileSync(new URL(`../${relativePath}`, import.meta.url), 'utf8');
}

/** Run a rule against a fixture and return its findings as "id: message" (sorted). */
export async function reportedMessages(makeRule: Rule, fixtureFile: string, config?: RuleConfig): Promise<string[]> {
  const { root } = await createModdle(fixture(fixtureFile), { zeebe });
  const reports = testRule({ moddleRoot: root, rule: makeRule(config) });
  return reports.map((report) => `${report.id}: ${report.message}`).sort();
}

/** Reported element ids, each once (a rule may report an element several times). */
export async function reportedElements(makeRule: Rule, fixtureFile: string, config?: RuleConfig): Promise<string[]> {
  const messages = await reportedMessages(makeRule, fixtureFile, config);
  return [...new Set(messages.map((message) => message.slice(0, message.indexOf(':'))))].sort();
}
