import { test } from 'node:test';
import assert from 'node:assert/strict';

import makeRule from '../../../lib/rules/rest-task-has-error-handling.js';
import { reportedElements } from '../support/lint.ts';

test('rest-task-has-error-handling reports REST tasks without errorExpression and error boundary', async () => {
  const ids = await reportedElements(makeRule, 'fixtures/rules/rest-task-has-error-handling.fixture.bpmn');
  assert.deepEqual(ids, ['Task_NoErrorHandling', 'Task_TimerOnly']);
});
