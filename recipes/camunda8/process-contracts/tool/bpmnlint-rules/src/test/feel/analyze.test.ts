import { test } from 'node:test';
import assert from 'node:assert/strict';

import { analyzeFeel, contextKeys, freeVariables, identityVariable } from '../../../lib/feel/analyze.js';

test('freeVariables returns root names without invoked functions', () => {
  assert.deepEqual(
    [...freeVariables('=if is defined(orderId) then orderId else bpmnError("E", error.message)')].sort(),
    ['error', 'orderId']
  );
  assert.deepEqual([...freeVariables('={ a: bike.name, b: for i in items return i.y }')].sort(), ['bike', 'items']);
  assert.deepEqual([...freeVariables('')], []);
});

test('analyzeFeel keeps the root of filtered paths and ignores names inside the filter', () => {
  const filtered = analyzeFeel('=response.body.bikes[status = expectedStatus][1].id');
  assert.deepEqual([...filtered.variables], ['response']);
  assert.deepEqual(filtered.paths, [{ root: 'response', steps: ['body', 'bikes', '[]', '[n]', 'id'] }]);
});

test('analyzeFeel excludes context keys, iteration variables and function parameters', () => {
  const scoped = analyzeFeel('={ a: bikeId, b: a + c, d: for i in items return i.x + (function(q) q + r)(1) }');
  assert.deepEqual([...scoped.variables].sort(), ['bikeId', 'c', 'items', 'r']);
});

test('analyzeFeel ignores function names and parameter names but keeps their arguments', () => {
  const invocation = analyzeFeel('=string length(bikeModel) + f(a: x) + (response.body).status');
  assert.deepEqual([...invocation.variables].sort(), ['bikeModel', 'response', 'x']);
  assert.ok(invocation.paths.some((p) => p.root === 'response' && p.steps.join('.') === 'body.status'));
});

test('identityVariable recognizes plain variable accesses only', () => {
  assert.equal(identityVariable('=bikeId'), 'bikeId');
  assert.equal(identityVariable(' = bikeId '), 'bikeId');
  assert.equal(identityVariable('=bike.id'), undefined);
  assert.equal(identityVariable('=if is defined(x) then x else null'), undefined);
});

test('contextKeys returns the top-level keys of a FEEL context', () => {
  assert.deepEqual(contextKeys('={ status: response.body.status, items: { nested: 1 }, "quoted": x }'), [
    'status',
    'items'
  ]);
  assert.deepEqual(contextKeys('=response.body'), []);
});
