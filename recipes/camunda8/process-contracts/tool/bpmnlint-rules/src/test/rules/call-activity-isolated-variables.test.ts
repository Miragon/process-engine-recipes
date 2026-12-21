import { test } from 'node:test';
import assert from 'node:assert/strict';

import makeRule from '../../../lib/rules/call-activity-isolated-variables.js';
import { reportedElements } from '../support/lint.ts';

test('call-activity-isolated-variables reports every call activity without both propagateAll* flags set to false', async () => {
  const ids = await reportedElements(makeRule, 'fixtures/rules/call-activity-isolated-variables.fixture.bpmn');
  assert.deepEqual(ids, ['CallActivity_ChildPropagated', 'CallActivity_Defaults', 'CallActivity_ParentPropagated']);
});
