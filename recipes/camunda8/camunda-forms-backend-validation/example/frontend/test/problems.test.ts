import { describe, expect, it } from 'vitest';
import { problemMessages, violationMessage } from '../src/api/problems.ts';

describe('the messages of a rejected submission', () => {
  it('name the field and the broken rule', () => {
    expect(violationMessage({ field: 'rejectionReason', code: 'required', params: {} })).toBe(
      'rejectionReason: a value is required.'
    );
    expect(violationMessage({ field: 'bikeModel', code: 'maxLength', params: { value: 60 } })).toBe(
      'bikeModel: enter at most 60 characters.'
    );
    expect(violationMessage({ field: 'x', code: 'somethingNew', params: {} })).toBe(
      'x: the value was rejected (somethingNew).'
    );
  });

  it('start with the detail of the problem', () => {
    const problem = {
      type: 'about:blank',
      title: 'Bad Request',
      status: 400,
      detail: 'The form submission was rejected',
      violations: [{ field: 'creditDecision', code: 'invalidOption', params: {} }]
    };

    expect(problemMessages(problem, 400)).toEqual([
      'The form submission was rejected',
      'creditDecision: choose one of the offered options.'
    ]);
    expect(problemMessages(undefined, 502)).toEqual(['The request failed with status 502.']);
  });
});
