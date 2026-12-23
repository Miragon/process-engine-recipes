import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

import { templateCatalog, templateDirs } from '../../../lib/repository/templates.js';

/** A BPMN directory with templates in the top-level .camunda folder, in a subfolder of it and next to a sub folder. */
function withTemplates(body: (bpmnDir: string) => void): void {
  const bpmnDir = mkdtempSync(join(tmpdir(), 'templates-'));
  try {
    const top = join(bpmnDir, '.camunda', 'element-templates');
    const vendor = join(top, 'vendor');
    const nested = join(bpmnDir, 'sub', '.camunda', 'element-templates');
    for (const dir of [vendor, nested]) {
      mkdirSync(dir, { recursive: true });
    }
    writeFileSync(join(top, 'Top.json'), '{ "id": "Top", "version": 1 }');
    writeFileSync(join(vendor, 'Vendor.json'), '{ "id": "Vendor", "version": 1 }');
    writeFileSync(join(nested, 'Nested.json'), '{ "id": "Nested", "version": 1 }');
    writeFileSync(join(nested, 'Shadowed.json'), '{ "id": "Top", "version": 2 }');
    body(bpmnDir);
  } finally {
    rmSync(bpmnDir, { recursive: true, force: true });
  }
}

test('templateDirs finds every .camunda/element-templates folder below the BPMN directory, nearest first', () => {
  withTemplates((bpmnDir) => {
    assert.deepEqual(templateDirs(bpmnDir), [
      join(bpmnDir, '.camunda', 'element-templates'),
      join(bpmnDir, 'sub', '.camunda', 'element-templates')
    ]);
  });
});

test('templateCatalog reads the templates of all folders and their subfolders; the nearest file wins an id', () => {
  withTemplates((bpmnDir) => {
    const catalog = templateCatalog(bpmnDir);
    assert.equal(catalog.has('Vendor'), true);
    assert.equal(catalog.has('Nested'), true);
    assert.equal(catalog.get('Top')?.version, '1');
    assert.equal(catalog.files('Top').length, 2);
  });
});

test('templateDirs is empty for a directory without templates or that does not exist', () => {
  assert.deepEqual(templateDirs(join(tmpdir(), 'does-not-exist-templates')), []);
});
