import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

import { SyncError } from '../../main/utils/errors.ts';
import { loadTemplates, readTemplate } from '../../main/templates/reader.ts';
import { BPMN, TEMPLATES } from '../support/fixtures.ts';

test('readTemplate keeps id, version and the hidden properties with their bindings', () => {
  const template = readTemplate(join(TEMPLATES, 'Fixture-Task.json'));
  assert.equal(template.id, 'Fixture-Task');
  assert.equal(template.version, 3);
  assert.deepEqual(
    template.hiddenProperties.map((property) => [property.binding.type, property.value]),
    [
      ['zeebe:taskDefinition', 'io.camunda:http-json:1'],
      ['zeebe:input', '=baseUrl + "/things"'],
      ['zeebe:taskHeader', 'PT10S']
    ]
  );
  assert.match(template.errorExpressionDefault ?? '', /^=if error.code = "404"/);
});

test('loadTemplates indexes the templates next to the models by id', () => {
  const templates = loadTemplates(BPMN);
  assert.deepEqual([...templates.keys()].sort(), ['Fixture-Task']);
});

test('unusable template files are errors that name the file', () => {
  const dir = mkdtempSync(join(tmpdir(), 'templates-'));
  try {
    const broken = join(dir, 'Broken.json');
    writeFileSync(broken, '{ not json');
    assert.throws(
      () => readTemplate(broken),
      (error) => error instanceof SyncError && error.message.includes('Broken.json')
    );

    const noVersion = join(dir, 'NoVersion.json');
    writeFileSync(noVersion, '{ "id": "X" }');
    assert.throws(() => readTemplate(noVersion), /numeric "version"/);

    const unsupported = join(dir, 'Unsupported.json');
    writeFileSync(
      unsupported,
      '{ "id": "U", "version": 1, "properties": [{ "type": "Hidden", "value": "x", "binding": { "type": "zeebe:property", "name": "x" } }] }'
    );
    assert.throws(() => readTemplate(unsupported), /unsupported binding type zeebe:property \(supported: zeebe:input/);
    rmSync(unsupported);

    rmSync(broken);
    rmSync(noVersion);
    const first = join(dir, '.camunda', 'element-templates');
    const second = join(dir, 'nested', '.camunda', 'element-templates');
    mkdirSync(first, { recursive: true });
    mkdirSync(second, { recursive: true });
    writeFileSync(join(first, 'A.json'), '{ "id": "Same", "version": 1 }');
    writeFileSync(join(second, 'B.json'), '{ "id": "Same", "version": 2 }');
    assert.throws(() => loadTemplates(dir), /defined twice/);
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
});
