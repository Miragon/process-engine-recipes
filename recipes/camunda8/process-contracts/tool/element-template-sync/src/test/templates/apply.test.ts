import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { join } from 'node:path';

import { BpmnModdle, type ModdleElement } from 'bpmn-moddle';
import zeebe from 'zeebe-bpmn-moddle/resources/zeebe.json' with { type: 'json' };

import { applyTemplate } from '../../main/templates/apply.ts';
import { ModdleEditor } from '../../main/bpmn/moddle-editor.ts';
import { loadTemplates, type Template } from '../../main/templates/reader.ts';
import { BPMN, FIXTURES } from '../support/fixtures.ts';

const moddle = new BpmnModdle({ zeebe });
const templates = loadTemplates(BPMN);

async function flowElement(file: string, id: string): Promise<ModdleElement> {
  const { rootElement } = await moddle.fromXML(readFileSync(join(FIXTURES, 'bpmn', file), 'utf8'));
  const element = rootElement.rootElements
    ?.flatMap((process) => process.flowElements ?? [])
    .find((candidate) => candidate.id === id);
  assert.ok(element, `${file} has no element ${id}`);
  return element;
}

function template(id: string): Template {
  const found = templates.get(id);
  assert.ok(found);
  return found;
}

test('applyTemplate sets the version and every hidden binding of a drifted task, then is idempotent', async () => {
  const task = await flowElement('drifted.bpmn', 'serviceTask_drifted');
  const editor = new ModdleEditor(moddle);

  assert.deepEqual(applyTemplate(editor, task, template('Fixture-Task')), [
    'version',
    'url',
    'header.retryBackoff',
    'header.errorExpression'
  ]);
  assert.deepEqual(applyTemplate(editor, task, template('Fixture-Task')), []);
});

test('applyTemplate leaves an element in sync untouched', async () => {
  const task = await flowElement('in-sync.bpmn', 'serviceTask_synced');
  assert.deepEqual(applyTemplate(new ModdleEditor(moddle), task, template('Fixture-Task')), []);
});

test('applyTemplate fills an empty error expression with the default of the template', async () => {
  const task = await flowElement('drifted.bpmn', 'serviceTask_emptyErrorExpression');
  assert.deepEqual(applyTemplate(new ModdleEditor(moddle), task, template('Fixture-Task')), ['header.errorExpression']);
});
