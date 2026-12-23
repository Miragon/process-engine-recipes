import { test } from 'node:test';
import assert from 'node:assert/strict';

import makeRule from '../../../lib/rules/call-activity-matches-signature.js';
import { reportedMessages, REPOSITORY_FIXTURES } from '../support/lint.ts';

test('call-activity-matches-signature checks inputs and outputs against the registry of the child process', async () => {
  const messages = await reportedMessages(makeRule, 'fixtures/repository/caller.fixture.bpmn', {
    bpmnDir: REPOSITORY_FIXTURES
  });
  assert.deepEqual(messages, [
    'CallActivity_EmptySource: Input(s) with empty source: bikeModel.',
    'CallActivity_ExtraInput: Input(s) not declared by "Process_ChildSigned": unknownInput.',
    'CallActivity_MissingInput: Missing input(s) for "Process_ChildSigned": bikeModel. Map every declared input (=null is allowed).',
    'CallActivity_UndeclaredOutput: Output(s) not declared by "Process_ChildSigned": errorOnlyOutput, innerOutput.',
    'CallActivity_UnknownProcess: Called process "Process_DoesNotExist" was not found in the repository.'
  ]);
});
