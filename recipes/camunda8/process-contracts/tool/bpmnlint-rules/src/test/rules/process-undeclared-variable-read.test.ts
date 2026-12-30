import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

import makeRule from '../../../lib/rules/process-undeclared-variable-read.js';
import { reportedElements, reportedMessages, REPOSITORY_FIXTURES } from '../support/lint.ts';

const READS_FIXTURE = 'fixtures/repository/reads.fixture.bpmn';

test('process-undeclared-variable-read reports only reads of unknown variables', async () => {
  const ids = await reportedElements(makeRule, READS_FIXTURE, { bpmnDir: REPOSITORY_FIXTURES });
  assert.deepEqual(ids, ['Flow_BadCondition', 'ReceiveTask_Bad', 'Task_ReadsUnknown', 'Timer_Bad', 'UserTask_Form']);
});

test('process-undeclared-variable-read also checks the reads of the form of a user task', async () => {
  const messages = await reportedMessages(makeRule, READS_FIXTURE, { bpmnDir: REPOSITORY_FIXTURES });
  assert.deepEqual(
    messages.filter((m) => m.startsWith('UserTask_Form: ')),
    [
      'UserTask_Form: form Form_Test: readonly field unknownReadonly reads undeclared variable(s): unknownReadonly. Declare them as input or write them in this process.',
      'UserTask_Form: form Form_Test: text template of text reads undeclared variable(s): missingTemplateVar. Declare them as input or write them in this process.'
    ]
  );
});

test('process-undeclared-variable-read names the unknown variables', async () => {
  const messages = await reportedMessages(makeRule, READS_FIXTURE, { bpmnDir: REPOSITORY_FIXTURES });
  assert.ok(messages.some((m) => m.startsWith('Task_ReadsUnknown: input x reads undeclared variable(s): missingVar.')));
  assert.ok(messages.some((m) => m.startsWith('Flow_BadCondition: condition reads undeclared variable(s): payloadd.')));
  assert.ok(messages.some((m) => m.startsWith('Timer_Bad: timeDuration reads undeclared variable(s): P1D.')));
});

test('process-undeclared-variable-read reports form and template files it cannot read at the definitions', async () => {
  const dir = mkdtempSync(join(tmpdir(), 'unreadable-files-'));
  try {
    writeFileSync(join(dir, 'Broken.form'), '{ not json');
    writeFileSync(join(dir, 'NoId.form'), '{ "components": [] }');
    const messages = await reportedMessages(makeRule, READS_FIXTURE, { bpmnDir: dir });
    const unreadable = messages.filter((m) => m.startsWith('Definitions_Reads: Cannot analyze'));
    assert.equal(unreadable.length, 2);
    assert.ok(unreadable.some((m) => m.includes('Broken.form')));
    assert.ok(unreadable.some((m) => m.includes('NoId.form') && m.includes('has no id')));
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
});

test('process-undeclared-variable-read takes a cluster secret for what it is, not for a variable named camunda', async () => {
  const ids = await reportedElements(makeRule, 'fixtures/rules/cluster-secrets.fixture.bpmn', {
    bpmnDir: REPOSITORY_FIXTURES
  });
  assert.deepEqual(ids, ['Task_ReadsCamunda', 'Task_ReadsCamundaVariable']);
});
