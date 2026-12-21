/**
 * The signature convention is implemented twice, for the moddle of the linted file and for the XML scanner over
 * the other files. This test keeps both readers in agreement on every BPMN fixture.
 */
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readdirSync, readFileSync } from 'node:fs';
import { join } from 'node:path';

import { createModdle } from 'bpmnlint/lib/testers/helper.js';
import zeebe from 'zeebe-bpmn-moddle/resources/zeebe.json' with { type: 'json' };

import { getElements, is, Type } from '../../../lib/model/moddle.js';
import { extractSignatures } from '../../../lib/repository/registry.js';
import { declaredInputs, declaredOutputs, hasIoMapping, topLevelStartEvents } from '../../../lib/model/signature.js';
import { xmlLocalName } from '../../../lib/model/convention.js';
import type { ModdleElement } from '../../../lib/types';
import { CONTRACT_FIXTURES, REPOSITORY_FIXTURES } from '../support/lint.ts';

function bpmnFiles(dir: string): string[] {
  return readdirSync(dir)
    .filter((name) => name.endsWith('.bpmn'))
    .map((name) => join(dir, name));
}

async function parse(xml: string): Promise<ModdleElement> {
  const { root } = await createModdle(xml, { zeebe });
  return root;
}

test('xmlLocalName maps moddle types to the scanner tag names', () => {
  assert.equal(xmlLocalName(Type.ErrorEventDefinition), 'erroreventdefinition');
  assert.equal(xmlLocalName(Type.Process), 'process');
});

for (const file of [...bpmnFiles(REPOSITORY_FIXTURES), ...bpmnFiles(CONTRACT_FIXTURES)]) {
  test(`the scanner and the moddle agree on the signatures in ${file}`, async () => {
    const xml = readFileSync(file, 'utf8');
    const root = await parse(xml);
    const fromScanner = extractSignatures(xml, file);
    const fromModdle = getElements(root, 'rootElements')
      .filter((element) => is(element, Type.Process))
      .map((process) => ({
        processId: process.id ?? '',
        hasSignature: topLevelStartEvents(process).some(hasIoMapping),
        inputs: declaredInputs(process),
        outputs: declaredOutputs(process)
      }));
    assert.deepEqual(
      fromScanner.map(({ processId, hasSignature, inputs, outputs }) => ({ processId, hasSignature, inputs, outputs })),
      fromModdle
    );
  });
}
