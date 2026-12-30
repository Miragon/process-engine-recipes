import { test } from 'node:test';
import assert from 'node:assert/strict';

import makeRule from '../../../lib/rules/element-template-applied.js';
import { WORKER_FIXTURES, reportedMessages } from '../support/lint.ts';

const WORKER_FIXTURE = 'fixtures/worker-repository/element-template.fixture.bpmn';
const MESSAGE_FIXTURE = 'fixtures/worker-repository/message-template.fixture.bpmn';

test('element-template-applied compares every task against the template of its worker', async () => {
  const messages = await reportedMessages(makeRule, WORKER_FIXTURE, { bpmnDir: WORKER_FIXTURES });
  assert.deepEqual(messages, [
    'Task_MissingInput: Input bikeId is missing, although Test-Worker declares it. It would be null at runtime.',
    'Task_MissingInput: Task header operation is missing, but Test-Worker fixes it to doIt. Apply the template again.',
    'Task_NoTemplate: Element has a job type but no element template. Its job type is generated from the worker: apply the template of that worker instead of writing the type by hand.',
    'Task_StaleVersion: Element uses version 1 of Test-Worker, but the build generates version 2. Apply the template again.',
    'Task_UnknownInput: Input bikeIdd is not declared by Test-Worker. Nothing reads it; remove it or add the parameter to the worker or the operation.',
    'Task_UnknownTemplate: Element template Test-DoesNotExist does not exist. Only the templates the build generates from the workers and the OpenAPI specs can be applied.',
    'Task_WrongJobType: Element has the job type miravelo:other:1, but Test-Worker binds miravelo:test:1. No worker serves this job type.'
  ]);
});

test('element-template-applied compares every message event against the template that names its message', async () => {
  const messages = await reportedMessages(makeRule, MESSAGE_FIXTURE, { bpmnDir: WORKER_FIXTURES });
  assert.deepEqual(messages, [
    // Which key is the process's business, but there has to be one.
    'Event_NoCorrelationKey: Message has no correlation key, although Test-Message needs one. The engine could not find the instance a published message belongs to.',
    // A message template without a message event definition can never match anything.
    'Event_NoMessage: Element carries Test-Message, which is a message template, but it has no message event definition.',
    // The element has to be what the template produces; an end event is not an intermediate catch event.
    'Event_WrongElementType: Element is a bpmn:EndEvent, but Test-Message produces a bpmn:IntermediateCatchEvent. Apply the template again.',
    // The name is fixed by the code; the model may not drift from it.
    'Event_WrongName: Message is named test.otherThing, but Test-Message fixes test.somethingHappened. Apply the template again.'
  ]);
});
