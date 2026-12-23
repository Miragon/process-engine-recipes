/**
 * bpmnlint plugin entry point: the contracts at every seam of a process model.
 *
 * - standard systems: rest-result-matches-schema, rest-task-has-error-handling, no-full-rest-response
 * - own job workers (and every other generated template): element-template-applied
 * - between processes: process-declares-signature, process-undeclared-variable-read,
 *   call-activity-matches-signature, call-activity-isolated-variables
 *
 * Rules are exported as path references (not as imported functions): the bpmnlint node resolver resolves the entry
 * relative to this package's main directory (dirname(require.resolve(pkg)) = lib/), i.e. lib/rules/<name>.js.
 */
const plugin = {
  configs: {
    recommended: {
      rules: {
        'process-contracts/rest-result-matches-schema': 'error',
        'process-contracts/rest-task-has-error-handling': 'error',
        'process-contracts/no-full-rest-response': 'error',
        'process-contracts/element-template-applied': 'error',
        'process-contracts/process-declares-signature': 'error',
        'process-contracts/process-undeclared-variable-read': 'error',
        'process-contracts/call-activity-matches-signature': 'error',
        'process-contracts/call-activity-isolated-variables': 'error'
      }
    }
  },
  rules: {
    'rest-result-matches-schema': './rules/rest-result-matches-schema',
    'rest-task-has-error-handling': './rules/rest-task-has-error-handling',
    'no-full-rest-response': './rules/no-full-rest-response',
    'element-template-applied': './rules/element-template-applied',
    'process-declares-signature': './rules/process-declares-signature',
    'process-undeclared-variable-read': './rules/process-undeclared-variable-read',
    'call-activity-matches-signature': './rules/call-activity-matches-signature',
    'call-activity-isolated-variables': './rules/call-activity-isolated-variables'
  }
};

export = plugin;
