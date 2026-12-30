import { test } from 'node:test';
import assert from 'node:assert/strict';
import { copyFileSync, mkdirSync, readFileSync, renameSync } from 'node:fs';
import { join } from 'node:path';

import { SyncError } from '../../main/utils/errors.ts';
import { formatReport, hasDrift } from '../../main/sync/report.ts';
import { runSync } from '../../main/sync/runner.ts';
import { FIXTURES, withBpmnCopy } from '../support/fixtures.ts';

test('check mode reports the drifted elements and writes nothing', async () => {
  await withBpmnCopy(async (bpmnDir) => {
    const before = readFileSync(join(bpmnDir, 'drifted.bpmn'), 'utf8');

    const report = await runSync({ bpmnDir, checkOnly: true });

    assert.deepEqual(report.changes, [
      'drifted.bpmn [serviceTask_drifted]: version, url, header.retryBackoff, header.errorExpression',
      'drifted.bpmn [serviceTask_emptyErrorExpression]: header.errorExpression'
    ]);
    assert.deepEqual(report.changedFiles, [join(bpmnDir, 'drifted.bpmn')]);
    assert.equal(hasDrift(report), true);
    assert.equal(readFileSync(join(bpmnDir, 'drifted.bpmn'), 'utf8'), before);
    assert.match(formatReport(report).at(-1) ?? '', /2 element\(s\) in 1 file\(s\) are out of sync/);
  });
});

test('write mode updates the drifted file so that a second run finds nothing', async () => {
  await withBpmnCopy(async (bpmnDir) => {
    const written = await runSync({ bpmnDir, checkOnly: false });
    assert.equal(written.changedFiles.length, 1);
    assert.equal(hasDrift(written), false);
    const xml = readFileSync(join(bpmnDir, 'drifted.bpmn'), 'utf8');
    assert.match(xml, /zeebe:modelerTemplateVersion="3"/);
    assert.match(xml, /<zeebe:header key="retryBackoff" value="PT10S" \/>/);
    assert.match(xml, /<zeebe:header key="errorExpression" value="=if error.code = &#34;404&#34;/);
    // The error expression of the task in sync was the modeler's own: the default never replaces it.
    assert.match(readFileSync(join(bpmnDir, 'in-sync.bpmn'), 'utf8'), /THING_TAKEN/);

    const again = await runSync({ bpmnDir, checkOnly: true });
    assert.deepEqual(again.changes, []);
    assert.deepEqual(formatReport(again), ['[element-template-sync] all templates applied.']);
  });
});

test('a reference to an unknown template is an error, not a silent skip', async () => {
  await withBpmnCopy(async (bpmnDir) => {
    copyFileSync(join(FIXTURES, 'bpmn', 'unknown-template.bpmn.txt'), join(bpmnDir, 'unknown.bpmn'));
    await assert.rejects(
      runSync({ bpmnDir, checkOnly: true }),
      (error) => error instanceof SyncError && error.message.includes('Fixture-DoesNotExist')
    );
  });
});

test('templates are read from every .camunda/element-templates folder next to the models', async () => {
  await withBpmnCopy(async (bpmnDir) => {
    // The templates one level down, next to a model folder: still found.
    const nested = join(bpmnDir, 'nested');
    mkdirSync(nested);
    renameSync(join(bpmnDir, '.camunda'), join(nested, '.camunda'));

    const report = await runSync({ bpmnDir, checkOnly: true });

    assert.equal(report.changedFiles.length, 1);
  });
});
