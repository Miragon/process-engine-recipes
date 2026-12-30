/**
 * The good/bad pairs of the contract checks (README: typing and contracts). The good model passes every signature
 * rule; the bad model is reported by the rule the pair is about.
 */
import { test } from 'node:test';
import assert from 'node:assert/strict';

import makeCallActivityIsolatedVariables from '../../../lib/rules/call-activity-isolated-variables.js';
import makeCallActivityMatchesSignature from '../../../lib/rules/call-activity-matches-signature.js';
import makeProcessDeclaresSignature from '../../../lib/rules/process-declares-signature.js';
import makeProcessUndeclaredVariableRead from '../../../lib/rules/process-undeclared-variable-read.js';
import type { Rule } from '../../../lib/types';
import { CONTRACT_FIXTURES, reportedMessages } from '../support/lint.ts';

const SIGNATURE_RULES: Rule[] = [
  makeProcessDeclaresSignature,
  makeProcessUndeclaredVariableRead,
  makeCallActivityMatchesSignature,
  makeCallActivityIsolatedVariables
];

const CONTRACT_CASES: Array<{ fixture: string; rule: Rule; expected: string[] }> = [
  {
    fixture: 'task-input-undeclared',
    rule: makeProcessUndeclaredVariableRead,
    expected: [
      'serviceTask_getBike: input bikeId reads undeclared variable(s): bikeIdd. Declare them as input or write them in this process.'
    ]
  },
  {
    fixture: 'gateway-condition-undeclared',
    rule: makeProcessUndeclaredVariableRead,
    expected: [
      'flow_approve: condition reads undeclared variable(s): orderDecision. Declare them as input or write them in this process.'
    ]
  },
  {
    fixture: 'call-activity-missing-input',
    rule: makeCallActivityMatchesSignature,
    expected: [
      'callActivity_reserveBike: Missing input(s) for "Process_ReserveBike": bikeModel. Map every declared input (=null is allowed).'
    ]
  },
  {
    fixture: 'call-activity-wrong-output',
    rule: makeCallActivityMatchesSignature,
    expected: ['callActivity_reserveBike: Output(s) not declared by "Process_ReserveBike": reservationState.']
  }
];

for (const { fixture, rule, expected } of CONTRACT_CASES) {
  test(`contract fixture ${fixture}: the good model passes all signature rules, the bad model is reported`, async () => {
    for (const signatureRule of SIGNATURE_RULES) {
      assert.deepEqual(
        await reportedMessages(signatureRule, `fixtures/contracts/${fixture}.good.bpmn`, {
          bpmnDir: CONTRACT_FIXTURES
        }),
        []
      );
    }
    assert.deepEqual(
      await reportedMessages(rule, `fixtures/contracts/${fixture}.bad.bpmn`, { bpmnDir: CONTRACT_FIXTURES }),
      expected
    );
  });
}
