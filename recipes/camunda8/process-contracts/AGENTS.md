# AGENTS.md

Open this folder as the project. Build with `./mvnw -B verify`; it needs Docker or Podman, because Camunda Process Test starts Camunda and its connectors in containers, and it downloads Node itself. The `build` in `recipe.yaml` adds a `git diff` over `example/bike-leasing/src/main/resources/bpmn` and the Process API, so commit what the build generates. `.npmrc` installs no npm package version younger than 7 days. `./orca-setup.sh` prepares a fresh worktree and starts nothing.

## What lives where

| Path | What it is |
| --- | --- |
| `tool/openapi-template-generator` | Java CLI: one REST connector element template per configured operation of a vendor's OpenAPI spec (the official Camunda generator plus the post-processing chain in `TemplatePostProcessor`), with the response contract `x-response-schema`, the base URL inlined into the hidden `url`, the default `errorExpression` of the config, and a version that rises only when the content changes (`TemplateWriter`). An operation id the spec does not have fails the build. |
| `tool/worker-template-generator` | Maven plugin: one element template per class with `@ElementTemplate` and a `@JobWorker` method, found by scanning the compiled classes. `@WorkerElements` moves a worker off the service task, `@MessageTemplate` describes a message event. |
| `tool/element-template-sync` | Node script (TypeScript, run through type stripping): reads the templates from every `.camunda/element-templates` folder below the models and applies each to the elements that reference it, the way the modeler applies a new template version: version and hidden properties. A missing or empty `errorExpression` gets the default of the template; an existing one stays. |
| `tool/bpmnlint-rules` | The lint plugin `bpmnlint-plugin-process-contracts`, TypeScript compiled to CommonJS in `lib/`. Sources in `src/main`, rule tests and fixtures in `src/test` (the repository lint skips `src/test`). It reads the templates from every `.camunda/element-templates` folder in the BPMN directory and its subdirectories, nearest first. |
| `example/credit-check-service/` | A standard system known only by its spec: `openapi.yaml`, vendored unchanged; `element-templates.config.yaml`, the operations the processes call (`operations` is a whitelist), the id prefix, base URL and authentication as cluster secret references (`=camunda.secrets.*`), timeouts, retry backoff and the default `errorExpression`. Every folder next to `bike-leasing/` with an `openapi.yaml` is such a system. |
| `example/bike-leasing/` | The Maven module of the bike leasing application. It implements only the job workers; Camunda runs the REST tasks with its connectors. |
| `example/bike-leasing/src/main/java/.../worker` | The own job workers. Each keeps its own `JOB_TYPE`: the code is the source of the job type (code, template, model). |
| `example/bike-leasing/src/main/java/.../process` | The Process API that bpmn-to-code generates from the models: element ids, variables, errors and job types. The tests take ids and variable names from it. |
| `example/bike-leasing/src/main/resources/bpmn` | The models `bike-leasing.bpmn` (`bikeLeasing`) and `credit-check.bpmn` (`creditCheck`), the `.bpmnlintrc` with the contract rules, and `.camunda/element-templates/{credit-check-service,workers}/`, where the modeler finds them. |
| `example/bike-leasing/src/test/java` | The process tests with Camunda Process Test and its connectors container (`connectors-enabled`); `CreditCheckService` plays the service with WireMock on the host, points the cluster secrets at it and validates every request and response against the spec. |
| `.bpmnlintrc` (root) | The repository standard only, for `scripts/lint-bpmn.sh`, which cannot load the recipe's plugin. |

## Generated, never edited by hand

- `example/bike-leasing/src/main/resources/bpmn/.camunda/element-templates/<system>/*.json`: from `example/<system>/`.
- `example/bike-leasing/src/main/resources/bpmn/.camunda/element-templates/workers/*.json`: from the worker classes.
- In the models: `zeebe:modelerTemplateVersion` and every hidden template property of an element with `zeebe:modelerTemplate` (task type, `url`, `method`, `operationPath`, request `body`, authentication). The sync overwrites them. It also puts the template's default `errorExpression` on a task without one.
- `example/bike-leasing/src/main/java/io/miragon/miravelo/leasing/process/`: the Process API, from the models.
- `tool/bpmnlint-rules/lib/` (gitignored).

The order in the build of `example/bike-leasing`: the Process API from the models as they are (`generate-sources`), REST templates (`generate-resources`), worker templates, the sync and the Process API again from the applied models (all `process-classes`), the models copied again into `target/classes` (`process-test-resources`), rule tests, sync tests and the lint at zero problems (`process-test-classes`), then the process tests. The second bpmn-to-code run is needed because job types and hidden inputs come from the templates; without it a changed job type reaches the committed API only in the next build.

## Rules for the models

- Change the models with the bpmn CLI (`npx -y @miragon/bpmn-cli@0.10.0`), not by hand. Keep ids in the `type_name` convention (`serviceTask_reportDecision`).
- Every process declares its signature: inputs as identity output mappings at the start event, the same outputs at every result end event. A call activity maps every input of its child, reads only its outputs, and sets `propagateAllParentVariables` and `propagateAllChildVariables` to `false`.
- A task that a worker or a standard system serves carries the generated template. The modeler fills only the visible inputs (including the defaults the modeler puts on a new task: retries, retry backoff, timeouts), `resultExpression` and, where the default does not fit, `errorExpression`.
- A job worker's result is invisible to the model: map it in an output mapping of the task (`contractId` on `serviceTask_sendContract`).
- Every REST task has an `errorExpression` for the documented error responses and an error boundary event.
- `npm run lint` in this folder (after `npm ci`) lints with the plugin; `scripts/lint-bpmn.sh recipes/camunda8/process-contracts` from the repository root lints with the repository standard. Both stay clean. `@miragon/rules/worker-topic-naming` is off in both `.bpmnlintrc`, because Camunda fixes the job type of the REST connector (`io.camunda:http-json:1`) and `element-template-applied` checks the job type of every own worker against its code. `camunda-compat/secrets` is on: the templates reference cluster secrets as `=camunda.secrets.<NAME>`, the format of Camunda 8.10. Camunda resolves such a reference only in the input mapping that names it, so the generator writes the base URL straight into `url`, not into a `baseUrl` input that `url` reads. `process-undeclared-variable-read` does not count `camunda.secrets.*` as a variable read.

## How to add

- **A rule:** a file in `tool/bpmnlint-rules/src/main/rules/`, registered in `src/main/index.ts` (rules and `recommended`), a test in `src/test/rules/` with a fixture in `src/test/fixtures/`. Read models through `src/main/model/`, other files (child processes, forms, templates) through `src/main/repository/`; bpmnlint passes no file path, `repository/locate.ts` finds the recipe from the plugin's own directory.
- **An operation of a known system:** add its `operationId` to `example/<system>/element-templates.config.yaml`, run `./mvnw -B verify`, apply the new template in the modeler and fill its inputs and expressions.
- **A system:** a folder `example/<system>/` with `openapi.yaml` and `element-templates.config.yaml` whose base URL and token are `=camunda.secrets.<NAME>` references, the cluster secrets in every Camunda cluster, and a stub like `CreditCheckService` whose initializer sets them as `camunda.process-test.cluster-secrets.*` for the tests.
- **A worker:** one class in `worker/` with `@ElementTemplate` (id, name, version, `inputDataClass`), a record with `@TemplateProperty` per input, and a `@JobWorker` method with a `JOB_TYPE` constant. No build change: the plugin finds it. Raise `version` when its inputs or job type change.

Commit the generated templates and models together with the change that caused them.
