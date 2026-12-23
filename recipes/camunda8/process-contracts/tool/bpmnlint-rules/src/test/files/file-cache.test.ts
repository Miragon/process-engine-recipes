import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, rmSync, utimesSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

import { createFileCache } from '../../../lib/files/file-cache.js';

test('createFileCache parses once per change and reports missing and invalid files', () => {
  const dir = mkdtempSync(join(tmpdir(), 'file-cache-'));
  try {
    let parsed = 0;
    const cache = createFileCache<number>((text) => {
      parsed++;
      const value = Number(text);
      if (Number.isNaN(value)) {
        throw new Error(`not a number: ${text}`);
      }
      return value;
    });
    const file = join(dir, 'value.txt');

    assert.deepEqual(cache.get(file), { status: 'missing' });

    writeFileSync(file, '1');
    assert.deepEqual(cache.get(file), { status: 'ok', value: 1 });
    assert.deepEqual(cache.get(file), { status: 'ok', value: 1 });
    assert.equal(parsed, 1);

    writeFileSync(file, '22');
    const future = new Date(Date.now() + 5000);
    utimesSync(file, future, future);
    assert.deepEqual(cache.get(file), { status: 'ok', value: 22 });
    assert.equal(parsed, 2);

    writeFileSync(file, 'abc');
    utimesSync(file, new Date(Date.now() + 10000), new Date(Date.now() + 10000));
    assert.deepEqual(cache.get(file), { status: 'invalid', reason: 'not a number: abc' });
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
});
