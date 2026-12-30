import { test } from 'node:test';
import assert from 'node:assert/strict';

import makeRule from '../../../lib/rules/no-full-rest-response.js';
import { reportedElements } from '../support/lint.ts';

test('no-full-rest-response reports only the bad cases', async () => {
  const ids = await reportedElements(makeRule, 'fixtures/rules/no-full-rest-response.fixture.bpmn');
  assert.deepEqual(ids, ['Task_BadContextBinding', 'Task_BadResultExpression', 'Task_BadResultVariable']);
});
