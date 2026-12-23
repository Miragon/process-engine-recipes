/**
 * Requires every REST connector task to say what happens when the call fails: either an errorExpression that turns
 * documented error responses into BPMN errors, or an attached error boundary event (usually both).
 *
 * Smallest template for a rule of your own: select the elements, inspect them through the accessors in
 * ../model/moddle.ts and ../model/mappings.ts, report with element id and a message that says how to fix it.
 */
import { Header, isRestTask } from '../model/connector';
import { attachedBoundaryEvents, hasEventDefinition, Type } from '../model/moddle';
import { elementId } from './define-rule';
import { taskHeader } from '../model/mappings';
import type { Rule, RuleCheck } from '../types';

const rule: Rule = () => {
  const check: RuleCheck = (node, reporter) => {
    if (!isRestTask(node)) {
      return;
    }
    const hasErrorExpression = (taskHeader(node, Header.ErrorExpression) ?? '').trim() !== '';
    const hasErrorBoundary = attachedBoundaryEvents(node).some((event) =>
      hasEventDefinition(event, Type.ErrorEventDefinition)
    );
    if (!hasErrorExpression && !hasErrorBoundary) {
      reporter.report(
        elementId(node),
        'REST task has no error handling. Add an errorExpression for the documented error responses or an error boundary event.'
      );
    }
  };

  return { check };
};

export = rule;
