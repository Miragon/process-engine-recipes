import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, readFileSync, rmSync, utimesSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

import { extractSignatures, ProcessRegistry } from '../../../lib/repository/registry.js';
import { REPOSITORY_FIXTURES } from '../support/lint.ts';

function signatureFixture(name: string): string {
  return readFileSync(join(REPOSITORY_FIXTURES, name), 'utf8');
}

test('extractSignatures reads inputs from top-level start events and outputs from result end events', () => {
  const [signature] = extractSignatures(signatureFixture('child-signed.bpmn'), 'child-signed.bpmn');
  assert.ok(signature);
  assert.equal(signature.processId, 'Process_ChildSigned');
  assert.equal(signature.hasSignature, true);
  assert.deepEqual(signature.inputs, ['bikeId', 'bikeModel']);
  assert.deepEqual(signature.outputs, ['result']);
});

test('extractSignatures marks a process without start ioMapping as unsigned', () => {
  const [unsigned] = extractSignatures(signatureFixture('child-unsigned.bpmn'), 'x');
  assert.equal(unsigned?.hasSignature, false);
});

test('ProcessRegistry reloads changed files and forgets deleted ones', () => {
  const dir = mkdtempSync(join(tmpdir(), 'signature-registry-'));
  try {
    const file = join(dir, 'a.bpmn');
    writeFileSync(file, signatureFixture('child-unsigned.bpmn'));
    const registry = new ProcessRegistry(dir);
    registry.refresh();
    assert.equal(registry.get('Process_ChildUnsigned')?.hasSignature, false);

    // Change the file (mtime deliberately set into the future in case the write lands in the same millisecond).
    writeFileSync(file, signatureFixture('child-signed.bpmn'));
    const future = new Date(Date.now() + 5000);
    utimesSync(file, future, future);
    registry.refresh();
    assert.equal(registry.get('Process_ChildUnsigned'), undefined);
    assert.deepEqual(registry.get('Process_ChildSigned')?.inputs, ['bikeId', 'bikeModel']);

    rmSync(file);
    registry.refresh();
    assert.equal(registry.get('Process_ChildSigned'), undefined);
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
});
