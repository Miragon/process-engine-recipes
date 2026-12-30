import { test } from 'node:test';
import assert from 'node:assert/strict';

import makeRule from '../../../lib/rules/rest-result-matches-schema.js';
import { fileURLToPath } from 'node:url';

import { reportedMessages, REST_FIXTURES } from '../support/lint.ts';

const FIXTURE = 'fixtures/rest-repository/rest-result.fixture.bpmn';
const UNREADABLE_TEMPLATES = fileURLToPath(new URL('../fixtures/templates-unreadable/', import.meta.url));
const REGENERATE =
  'Regenerate the element templates: ./mvnw -B verify in the recipe root.';

test('rest-result-matches-schema checks response paths against the contract of the applied template', async () => {
  const messages = await reportedMessages(makeRule, FIXTURE, { bpmnDir: REST_FIXTURES });
  assert.deepEqual(messages, [
    'Task_DuplicateTemplate: Element template id "Test-Duplicate" is defined by several files: .camunda/element-templates/Test-Duplicate-A.json, .camunda/element-templates/Test-Duplicate-B.json. Keep one of them.',
    'Task_EitherTypo: resultExpression reads response.body.jobid: body has no field "jobid" (known fields: jobId) (Test-ArchiveThing).',
    'Task_ErrorTypo: errorExpression reads error.variables.response.body.detai: body has no field "detai" (known fields: detail) (Test-GetThing).',
    'Task_ErrorTypo: resultExpression reads response.payload: the connector response has no field "payload" (known fields: status, headers, body, document) (Test-GetThing).',
    `Task_MalformedContract: Element template "Test-Malformed" carries a malformed x-response-schema (x-response-schema.success is not a list). ${REGENERATE}`,
    'Task_NoContent: resultExpression reads response.body.anything: the operation documents no response body (Test-NoContent).',
    `Task_NoContract: Element template "Test-Template" carries no x-response-schema. ${REGENERATE}`,
    'Task_NoTemplate: REST task has no element template. Apply the generated template of the operation in the modeler.',
    'Task_Typo: resultExpression reads response.body.nmae: body has no field "nmae" (known fields: name, count, items, address, meta) (Test-GetThing).',
    `Task_UnknownTemplate: Element template "Test-DoesNotExist" not found. ${REGENERATE}`,
    'Task_WrongShape: resultExpression reads response.body.address[n]: body.address is not a list (known fields: city, addition) (Test-GetThing).',
    'Task_WrongShape: resultExpression reads response.body.name.first: body.name is a string and has no field "first" (Test-GetThing).'
  ]);
});

test('rest-result-matches-schema names unreadable template files when a template is not found', async () => {
  const messages = await reportedMessages(makeRule, FIXTURE, { bpmnDir: UNREADABLE_TEMPLATES });
  const goodTask = messages.find((message) => message.startsWith('Task_Good:'));
  assert.match(
    goodTask ?? '',
    /^Task_Good: Element template "Test-GetThing" not found\. Unreadable template file\(s\): \.camunda\/element-templates\/Broken\.json \(.+\)\. Regenerate/
  );
});
