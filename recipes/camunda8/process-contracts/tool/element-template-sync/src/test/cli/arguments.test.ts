import { test } from 'node:test';
import assert from 'node:assert/strict';

import { parseArguments } from '../../main/cli/arguments.ts';

test('parseArguments reads the BPMN directory and the check flag in any order', () => {
  assert.deepEqual(parseArguments(['bpmn']), { bpmnDir: 'bpmn', checkOnly: false });
  assert.deepEqual(parseArguments(['--check', 'bpmn']), { bpmnDir: 'bpmn', checkOnly: true });
});

test('parseArguments rejects a missing directory, extra arguments and unknown flags', () => {
  assert.equal(parseArguments([]), undefined);
  assert.equal(parseArguments(['templates', 'bpmn']), undefined);
  assert.equal(parseArguments(['bpmn', '--write']), undefined);
});
