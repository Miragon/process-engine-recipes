/**
 * Reports a REST connector task that forwards the whole response or response body into the process instead of
 * mapping the fields it needs.
 *
 * Allowed:
 *   resultExpression = ={ status: response.body.status, items: response.body.items }
 *
 * Reported:
 *   - a result variable                              -> stores the whole response
 *   - resultExpression = =response.body / =response
 *   - a context key bound directly to response(.body), e.g. ={ data: response.body }
 *   - an output mapping with source =response(.body)
 */
import { Header, isRestTask } from '../model/connector';
import { elementId } from './define-rule';
import { stripFeelPrefix } from '../feel/analyze';
import { outputMappings, taskHeader } from '../model/mappings';
import type { Rule, RuleCheck } from '../types';

const FIX = 'Map only the required fields instead.';

/** Does the expression forward the whole response or body? Deliberately conservative to avoid false positives. */
function forwardsWholeResponse(expression: string | undefined): boolean {
  const flat = stripFeelPrefix(expression).replace(/\s+/g, ' ');
  if (!flat) {
    return false;
  }
  // The expression is the whole response or body: "response", "response.body".
  if (/^response(\.body)?$/.test(flat)) {
    return true;
  }
  // A context entry binds a key to the whole response or body: "{ data: response.body }", "{ x: response, ... }".
  // No match for a field access: "{ status: response.body.status }".
  return /:\s*response(\.body)?\s*(,|}|$)/.test(flat);
}

/** The first finding of the task, in the order result variable, result expression, output mappings. */
function finding(node: Parameters<RuleCheck>[0]): string | undefined {
  const resultVariable = (taskHeader(node, Header.ResultVariable) ?? '').trim();
  if (resultVariable !== '') {
    return `Result variable "${resultVariable}" stores the entire REST response. ${FIX}`;
  }
  if (forwardsWholeResponse(taskHeader(node, Header.ResultExpression))) {
    return `Result expression forwards the entire REST response. ${FIX}`;
  }
  for (const [target, source] of outputMappings(node)) {
    if (forwardsWholeResponse(source)) {
      return `Output mapping "${target}" forwards the entire REST response. ${FIX}`;
    }
  }
  return undefined;
}

const rule: Rule = () => {
  const check: RuleCheck = (node, reporter) => {
    if (!isRestTask(node)) {
      return;
    }
    const message = finding(node);
    if (message) {
      reporter.report(elementId(node), message);
    }
  };

  return { check };
};

export = rule;
