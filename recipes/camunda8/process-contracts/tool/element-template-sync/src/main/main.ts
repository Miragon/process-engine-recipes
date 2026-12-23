// Applies the Camunda element templates to every BPMN element that references one, the same way the modeler does
// when a new template version is applied: through bpmn-moddle, the object model and serializer of the modeler.
// Only what the template dictates changes in the BPMN (version and hidden properties, above all the request body);
// editable inputs (parameters, result expressions, ...) belong to the user and stay untouched. A missing or empty
// error expression gets the default of the template.
// The templates are read from every .camunda/element-templates folder below the BPMN directory, where the modeler
// finds them too.
//
// Usage: node src/main/main.ts <bpmnDir> [--check]
//   without flag: writes the updated BPMN files
//   --check:      writes nothing, exit code 1 on drift (CI gate)
//
// Exit codes: 0 in sync or written, 1 drift found in check mode, 2 usage or a template/model problem.

import { parseArguments, USAGE } from './cli/arguments.ts';
import { SyncError } from './utils/errors.ts';
import { formatReport, hasDrift } from './sync/report.ts';
import { runSync } from './sync/runner.ts';

const EXIT_DRIFT = 1;
const EXIT_ERROR = 2;

const options = parseArguments(process.argv.slice(2));
if (!options) {
  console.error(USAGE);
  process.exit(EXIT_ERROR);
}

try {
  const report = await runSync(options);
  for (const line of formatReport(report)) {
    console.log(line);
  }
  if (hasDrift(report)) {
    process.exit(EXIT_DRIFT);
  }
} catch (error) {
  if (error instanceof SyncError) {
    console.error(`[element-template-sync] ${error.message}`);
    process.exit(EXIT_ERROR);
  }
  throw error;
}
