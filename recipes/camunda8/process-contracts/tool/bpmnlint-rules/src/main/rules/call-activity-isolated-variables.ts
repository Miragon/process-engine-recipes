/**
 * Reports call activities that share variables with the called process implicitly.
 *
 * By default Zeebe passes all variables of the caller scope to the child instance (propagateAllParentVariables)
 * and copies all child variables back on completion (propagateAllChildVariables). Both bypass the explicit
 * signature of the child process and cause side effects. Both flags must therefore be "false": variables flow
 * only through the input and output mappings of the call activity.
 */
import { extension, getBoolean, is, Type } from '../model/moddle';
import { elementId } from './define-rule';
import type { Rule, RuleCheck } from '../types';

const REQUIRED_FLAGS = ['propagateAllParentVariables', 'propagateAllChildVariables'] as const;

const rule: Rule = () => {
  const check: RuleCheck = (node, reporter) => {
    if (!is(node, Type.CallActivity)) {
      return;
    }
    const calledElement = extension(node, Type.CalledElement);
    if (!calledElement) {
      return;
    }

    // A missing attribute means the Zeebe default, which is true.
    const notIsolated = REQUIRED_FLAGS.filter((flag) => getBoolean(calledElement, flag) !== false);
    if (notIsolated.length > 0) {
      reporter.report(
        elementId(node),
        `Call activity shares variables implicitly. Set ${notIsolated.join(' and ')} to false and map variables explicitly.`
      );
    }
  };

  return { check };
};

export = rule;
