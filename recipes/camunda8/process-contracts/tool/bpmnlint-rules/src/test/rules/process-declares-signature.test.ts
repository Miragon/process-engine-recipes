import { test } from 'node:test';
import assert from 'node:assert/strict';

import makeRule from '../../../lib/rules/process-declares-signature.js';
import { reportedElements } from '../support/lint.ts';

test('process-declares-signature reports missing start signature, duplicates, undeclared derivations and incomplete end events', async () => {
  const ids = await reportedElements(makeRule, 'fixtures/rules/process-declares-signature.fixture.bpmn');
  assert.deepEqual(ids, [
    'EndEvent_MissesOutput',
    'StartEvent_DerivedUndeclared',
    'StartEvent_DuplicateInput',
    'StartEvent_NoSignature'
  ]);
});
