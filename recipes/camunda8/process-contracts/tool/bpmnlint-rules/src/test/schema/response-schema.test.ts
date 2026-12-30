import { test } from 'node:test';
import assert from 'node:assert/strict';

import { checkPath, parseContract, type ResponseSchema } from '../../../lib/schema/response-schema.js';

const thing = {
  type: 'object',
  properties: {
    name: { type: 'string' },
    tags: { type: 'array', items: { type: 'string' } },
    meta: { type: 'object' }
  }
};

const contract = parseContract({
  id: 'Test-ListThings',
  'x-response-schema': {
    success: [{ type: 'array', items: thing, description: 'ignored keyword' }],
    error: [{ type: 'object', properties: { detail: { type: 'string' } } }]
  }
});

function successSchema(): ResponseSchema {
  const schema = contract?.success[0];
  assert.ok(schema);
  return schema;
}

test('parseContract reads both sides and ignores other keywords', () => {
  assert.equal(contract?.success.length, 1);
  assert.equal(contract?.error.length, 1);
  assert.equal(parseContract({ id: 'Test-Plain' }), undefined);
});

test('parseContract rejects a malformed contract', () => {
  assert.throws(() => parseContract({ 'x-response-schema': [] }), /x-response-schema is not an object/);
  assert.throws(
    () => parseContract({ 'x-response-schema': { success: { type: 'object' }, error: [] } }),
    /x-response-schema.success is not a list/
  );
});

test('checkPath follows FEEL list semantics: projection on lists, index into elements, scalars end the path', () => {
  const list = successSchema();
  assert.deepEqual(checkPath(list, ['name']), { ok: true });
  assert.deepEqual(checkPath(list, ['[n]', 'name']), { ok: true });
  assert.deepEqual(checkPath(list, ['[n]', 'tags', '[]']), { ok: true });
  assert.deepEqual(checkPath(list, ['[n]', 'name', 'first']), {
    ok: false,
    at: 'body[n].name',
    reason: 'is a string and has no field "first"',
    known: []
  });
  assert.deepEqual(checkPath(list, ['[n]', 'name', '[]']), {
    ok: false,
    at: 'body[n].name',
    reason: 'is not a list',
    known: []
  });
});

test('checkPath names the known fields of an object', () => {
  assert.deepEqual(checkPath(successSchema(), ['[n]', 'nmae']), {
    ok: false,
    at: 'body[n]',
    reason: 'has no field "nmae"',
    known: ['name', 'tags', 'meta']
  });
});

test('checkPath allows everything below a free-form object', () => {
  assert.deepEqual(checkPath(successSchema(), ['[n]', 'meta', 'anything', '[]', 'deeper']), { ok: true });
});
