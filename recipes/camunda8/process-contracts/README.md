# camunda8-process-contracts

Your process calls a standard system you know only from its OpenAPI docs, so a wrong path, a misread response field or a drifted job worker shows up only as an incident at runtime. This recipe turns every seam of the model into a contract that the lint and the process tests check before you deploy.

**Serves:** teams that orchestrate systems they only know by their API docs and still want to test and lint everything before deploying to Camunda 8.

![bpmn-js with the properties panel and the recipe's lint plugin: the task Get credit score is selected, the panel shows the applied template CreditCheck-GetScore and its result expression, and rest-result-matches-schema reports that the body has no field creditScore](images/modeler-lint-error.png)

## Ingredients

| Component | Version |
| --- | --- |
| Camunda 8 | 8.10.13 |
| Java | 21 |
| Camunda connectors (connectors image of the process tests, OpenAPI generator, template SDK) | 8.10.11 |
| Spring Boot | 4.2.0 |
| Node.js (downloaded by the build) | 24.19.0 |
| bpmnlint | 12.2.0 |
| [`@miragon/bpmnlint-plugin-rules`](https://miragon.github.io/bpmnlint-rules/) | 0.26.0 |
| [bpmn-to-code](https://github.com/Miragon/bpmn-to-code) | 7.2.1 |
| WireMock | 3.13.2 |
| swagger-request-validator | 2.46.1 |

You need a JDK 21, Docker or Podman for Camunda Process Test, and git. The Maven wrapper brings Maven, and `frontend-maven-plugin` downloads Node into `node/`. Java versions are pinned in [`pom.xml`](pom.xml) and [`example/bike-leasing/pom.xml`](example/bike-leasing/pom.xml), npm versions in [`package.json`](package.json) and the `package.json` of each tool. [`.npmrc`](.npmrc) installs no package version younger than 7 days.

## How it works

MiraVelo leases bikes. Its process team owns two processes and the bike-leasing application with three job workers. The credit check is a standard system the team knows only by its OpenAPI spec. The main process [`bikeLeasing`](example/bike-leasing/src/main/resources/bpmn/bike-leasing.bpmn) validates the application, calls the child process `creditCheck` and sends the contract or the rejection.

![The process bikeLeasing: validate application, the call activity Check credit, customer solvent or not, send the contract or the rejection](images/bike-leasing.png)

The child [`creditCheck`](example/bike-leasing/src/main/resources/bpmn/credit-check.bpmn) asks the credit-check service for a score and reports a positive decision back to it.

![The child process creditCheck: get the credit score, score sufficient or not, report the decision; error boundary events for a customer the service does not know](images/credit-check.png)

### The components

![The components in production: Camunda runs bikeLeasing and creditCheck, hands the worker jobs to the bike-leasing application and runs the REST tasks in its connectors, which read the cluster secrets CREDIT_CHECK_* and call GET /scores and POST /decisions of the credit-check service over HTTPS; GET /reports exists in the spec but is not called](images/components.excalidraw.png)

- **Camunda 8** runs the processes and, in its connectors, the REST tasks. Base URL and token of the credit-check service are cluster secrets (`camunda.secrets.CREDIT_CHECK_BASE_URL`, `camunda.secrets.CREDIT_CHECK_TOKEN`).
- **The bike-leasing application** is a Spring Boot app with the three job workers and nothing else.
- **The credit-check service** is known only by [`openapi.yaml`](example/credit-check-service/openapi.yaml).

### The seams

Every task that calls something outside the model is a seam. Each seam gets a contract from a source the build reads:

![bikeLeasing and creditCheck with a marker on every seam: worker templates on Validate application, Send contract and Send rejection from their worker classes; the signature of creditCheck on the call activity Check credit; REST templates on Get credit score and Report decision from the operations getScore and reportDecision of the credit-check service](images/seams.png)

| Seam | Contract | Source | Checked by |
| --- | --- | --- | --- |
| Standard system | one element template per operation: URL, method, body, authentication and the response schema `x-response-schema` | the service's [`openapi.yaml`](example/credit-check-service/openapi.yaml) and the operations in [`element-templates.config.yaml`](example/credit-check-service/element-templates.config.yaml) | `rest-result-matches-schema`, `rest-task-has-error-handling`, `no-full-rest-response`, `element-template-applied`; process tests against a spec-validated stub |
| Own job worker | one element template per worker: job type and inputs | `@ElementTemplate`, the input record and `@JobWorker` of the [worker class](example/bike-leasing/src/main/java/io/miragon/miravelo/leasing/worker/SendContractWorker.java) | `element-template-applied`; the process tests run the workers |
| Between processes | a signature: inputs at the start event, the same outputs at every result end event; isolated call activities | the models | `process-declares-signature`, `process-undeclared-variable-read`, `call-activity-matches-signature`, `call-activity-isolated-variables` |

The templates lie next to the models, in [`.camunda/element-templates/`](example/bike-leasing/src/main/resources/bpmn/.camunda/element-templates) of the Spring resources. The lint plugin reads every `.camunda/element-templates` folder in the BPMN folder and its subfolders. The [Miragon BPMN Modeler for VS Code](https://miragon.github.io/bpmn-modeler/vscode/features/element-template-chooser) collects the same folders from the diagram's folder up to the workspace root, so the generated templates show up in its chooser without any setup.

### The build

`./mvnw -B verify` builds the module [`example/bike-leasing`](example/bike-leasing). It generates the contracts, writes them into the models and checks them:

```mermaid
flowchart LR
    spec[/"openapi.yaml<br/>element-templates.config.yaml"/] --> restgen["OpenAPI generator"]
    code[/"worker classes"/] --> workergen["worker plugin"]
    restgen --> templates[(".camunda/element-templates")]
    workergen --> templates
    templates --> sync["sync"] --> models[("models")]
    models --> api["bpmn-to-code"] --> processapi[("Process API")]
    models --> lint["lint and rule tests"]
    processapi --> tests["process tests"]
    models --> tests
    lint --> gate{"git diff"}
    tests --> gate
```

| Step | Tool | Phase |
| --- | --- | --- |
| REST templates | [`tool/openapi-template-generator`](tool/openapi-template-generator): the official Camunda OpenAPI generator plus a post-processing chain; one template per operation in the whitelist, a version that rises only when the content changes | `generate-resources` |
| Worker templates | [`tool/worker-template-generator`](tool/worker-template-generator): a Maven plugin that scans the compiled classes for `@ElementTemplate` with a `@JobWorker` method | `process-classes` |
| Sync | [`tool/element-template-sync`](tool/element-template-sync): applies each template to the elements that carry it, as the modeler does for a new template version (`zeebe:modelerTemplateVersion` and every hidden property), and fills a missing or empty `errorExpression` with the template's default; inputs, `resultExpression` and an existing `errorExpression` stay as modeled | `process-classes` |
| Process API | bpmn-to-code: element ids, variables, errors and job types as constants in `src/main/java`; it runs before compiling and again after the sync, because job types and hidden inputs come from the templates | `generate-sources`, `process-classes` |
| Lint | [`bpmnlint-plugin-process-contracts`](tool/bpmnlint-rules) over both models at zero problems, warnings included, after the rule and sync tests | `process-test-classes` |
| Process tests | see below | `test` |

The `build` in [`recipe.yaml`](recipe.yaml) ends with `git diff --exit-code` over the models, the templates and the Process API. A change whose generated files are not committed fails the build.

### The process tests

[`BikeLeasingProcessTest`](example/bike-leasing/src/test/java/io/miragon/miravelo/leasing/BikeLeasingProcessTest.java) runs both processes with Camunda Process Test. It starts Camunda and the connectors image in containers (`connectors-enabled`); the workers of the application run for real. [`CreditCheckService`](example/bike-leasing/src/test/java/io/miragon/miravelo/leasing/CreditCheckService.java) plays the service with WireMock on the host. It makes the port reachable from the containers through Testcontainers (`host.testcontainers.internal`), sets the cluster secrets to the stub and validates every recorded request and stubbed response against the spec:

```mermaid
sequenceDiagram
    participant T as Process test
    participant C as Camunda (container)
    participant R as Connectors (container)
    participant W as WireMock (stub on the host)
    participant V as Validator (openapi.yaml)
    T->>C: start bikeLeasing
    C->>R: job io.camunda:http-json:1
    R->>W: GET /scores/{customerId}
    W-->>R: 200 with the stubbed body
    R-->>C: complete job with resultExpression
    T->>C: assert path and variables
    T->>V: every request and response of the test
    V-->>T: violations, expected empty
```

The tests take element ids and variable names from the [Process API](example/bike-leasing/src/main/java/io/miragon/miravelo/leasing/process). The workers keep their own `JOB_TYPE` constants, because here the code is the source of the job type.

### The contracts in the model

A REST task after the build. The modeler wrote the input `customerId` and the result expression. The error expression is the template's default, everything else comes from the template:

```xml
<bpmn:serviceTask id="serviceTask_getCreditScore" name="Get credit score"
    zeebe:modelerTemplate="CreditCheck-GetScore" zeebe:modelerTemplateVersion="1">
  <zeebe:taskDefinition type="io.camunda:http-json:1" retries="3" />
  <zeebe:input source="=customerId" target="customerId" />
  <zeebe:input source="=camunda.secrets.CREDIT_CHECK_TOKEN" target="authentication.token" />
  <zeebe:input source="=&#34;/scores/&#34;+string(customerId)" target="operationPath" />
  <zeebe:input source="GET" target="method" />
  <zeebe:input source="= camunda.secrets.CREDIT_CHECK_BASE_URL + operationPath" target="url" />
  ...
  <zeebe:header key="resultExpression" value="={creditScore: response.body.score}" />
  <zeebe:header key="errorExpression" value="=if error.code = &#34;404&#34; then bpmnError(&#34;CUSTOMER_UNKNOWN&#34;, error.message) else null" />
```

The call activity passes exactly the signature of `creditCheck`:

```xml
<bpmn:callActivity id="callActivity_checkCredit" name="Check credit">
  <zeebe:calledElement processId="creditCheck" propagateAllChildVariables="false" propagateAllParentVariables="false" />
  <zeebe:input source="=customerId" target="customerId" />
  <zeebe:input source="=monthlyRate" target="monthlyRate" />
  <zeebe:output source="=solvent" target="solvent" />
  <zeebe:output source="=rejectionReason" target="rejectionReason" />
```

The rules of `plugin:process-contracts/recommended`, all errors:

| Rule | Reports |
| --- | --- |
| `rest-result-matches-schema` | a `response.body...` path in `resultExpression`, or `error.variables.response.body...` in `errorExpression`, that the response schema of the template does not have; a REST task without template |
| `rest-task-has-error-handling` | a REST task with neither `errorExpression` nor error boundary event |
| `no-full-rest-response` | a result variable or expression that stores the whole response instead of mapping fields |
| `element-template-applied` | a missing or stale template: version, element type, job type, fixed headers, an input the template does not declare, a required input the element lacks |
| `process-declares-signature` | a start event without signature, an end event that misses an output the other end events set |
| `process-undeclared-variable-read` | a FEEL read of a variable that is neither an input nor written in the process; a cluster secret `camunda.secrets.<name>` is no variable |
| `call-activity-matches-signature` | a missing or unknown input of the child, an output the child does not declare, a child that does not exist |
| `call-activity-isolated-variables` | a call activity that propagates all variables in either direction |

## Cook it

```bash
./mvnw -B verify
```

The first run downloads Maven, Node, the npm packages and the images of Camunda and the connectors. Then lint the models without Maven:

```bash
npm ci
npm run lint
```

Break a contract and lint again. In [`credit-check.bpmn`](example/bike-leasing/src/main/resources/bpmn/credit-check.bpmn), change the result expression of `serviceTask_getCreditScore` to `={creditScore: response.body.creditScore}`:

```text
serviceTask_getCreditScore  error  resultExpression reads response.body.creditScore: body has no field "creditScore" (known fields: customerId, score, rating, checkedAt) (CreditCheck-GetScore).  process-contracts/rest-result-matches-schema
```

Revert with `git checkout -- example`.

## Taste test

The `build` in [`recipe.yaml`](recipe.yaml) is the proof. It runs 43 tests of the OpenAPI generator, 38 of the worker plugin, 53 rule tests, 12 sync tests, the lint of both models at zero problems, 5 process tests that reach every result end event of `bikeLeasing` and `creditCheck`, and the `git diff` over the generated files. A second run changes nothing.

Each contract fails like this when you break it:

| Change | Result |
| --- | --- |
| A typo in a read variable | `serviceTask_validateApplication  error  input bikeId reads undeclared variable(s): bikeI. ...` |
| An end event without one of the outputs | `endEvent_customerNotCreditworthy  error  End event does not set output(s) declared at other end events: rejectionReason. ...` |
| A call activity with an extra input | `callActivity_checkCredit  error  Input(s) not declared by "creditCheck": bikeId.` |
| A response field the spec does not document | `serviceTask_getCreditScore  error  resultExpression reads response.body.creditScore: body has no field "creditScore" (known fields: customerId, score, rating, checkedAt) (CreditCheck-GetScore).` |
| A REST task whose `errorExpression` was deleted | the sync writes the template's default back: `[element-template-sync] credit-check.bpmn [serviceTask_getCreditScore]: header.errorExpression` |
| A worker input renamed in the code, model unchanged | the worker template changes, the lint reports two errors on `sendTask_sendRejection`: `Input rejectionReason is not declared by io.miragon.miravelo.SendRejection. ...` and `Input reason is missing, although io.miragon.miravelo.SendRejection declares it. It would be null at runtime.` |
| A path renamed in the spec, stubs unchanged | the template and `credit-check.bpmn` take the new path, and the process tests fail: `credit-check-service GET /credit-scores/C-0815: GET on path '/credit-scores/{customerId}' defines a response schema but no response body found.` The template and the model differ from the committed ones, so `git diff --exit-code` stops an uncommitted change as well |
| A stub that answers outside the spec | `credit-check-service GET /scores/C-0815: [Path '/rating'] Instance value ("Z") not found in enum (possible values: ["A","B","C","D","E"])` |

`scripts/lint-bpmn.sh recipes/camunda8/process-contracts` from the repository root lints the models with the repository standard in the root [`.bpmnlintrc`](.bpmnlintrc). CI runs it before the build.

## Take it home

| You want | Copy | Adapt |
| --- | --- | --- |
| The lint rules | [`tool/bpmnlint-rules`](tool/bpmnlint-rules) as a workspace or `file:` dependency; extend `plugin:process-contracts/recommended` in the `.bpmnlintrc` next to your models | `bpmnDir` per rule, if your models are not in `example/bike-leasing/src/main/resources/bpmn` |
| REST templates | [`tool/openapi-template-generator`](tool/openapi-template-generator), a folder per service like [`example/credit-check-service`](example/credit-check-service) and the `exec-maven-plugin` execution of [`example/bike-leasing/pom.xml`](example/bike-leasing/pom.xml) | one `element-templates.config.yaml` per service |
| Worker templates | [`tool/worker-template-generator`](tool/worker-template-generator) and its plugin block | `outputDirectory` |
| The sync | [`tool/element-template-sync`](tool/element-template-sync) and the npm executions of `example/bike-leasing/pom.xml` | the BPMN folder; run it after both generators |
| The Process API | the bpmn-to-code plugin block with both executions | `packagePath` and `filePattern` |
| Stub validation | [`CreditCheckService`](example/bike-leasing/src/test/java/io/miragon/miravelo/leasing/CreditCheckService.java) | the spec and the secret names |

Every rule that reads other files takes the option `bpmnDir`, relative to the nearest `.bpmnlintrc` above the plugin:

```json
"process-contracts/rest-result-matches-schema": ["error", { "bpmnDir": "src/main/resources/bpmn" }]
```

[`element-templates.config.yaml`](example/credit-check-service/element-templates.config.yaml) takes these keys; a value that starts with `=` is FEEL:

| Key | Meaning |
| --- | --- |
| `idPrefix` | prefix of every template id and name, for example `CreditCheck-` gives `CreditCheck-GetScore` |
| `baseUrl` | replaces the servers of the spec, usually a cluster secret such as `=camunda.secrets.CREDIT_CHECK_BASE_URL` |
| `authentication` | `type: none`, `basic` with `username` and `password`, or `bearer` with `token`; values as secrets |
| `connectionTimeoutInSeconds`, `readTimeoutInSeconds` | defaults of the two timeouts, `20` |
| `retryBackoff` | ISO 8601 duration, default `PT10S` |
| `defaultErrorExpression` | default of the editable `errorExpression`; the sync writes it into a REST task that has none |
| `operations` | the whitelist: the `operationId`s that get a template; an id the spec does not have fails the build |

## Kitchen notes

- **Never edit generated files.** The next build overwrites the templates, the hidden properties in the models and the Process API. Change the spec, the config or the worker and commit what the build writes.
- **The build writes into the source tree.** Templates then cannot lag behind their source. The `git diff` gate makes it visible, so it fails on a working tree with uncommitted generated changes.
- **The whitelist keeps large specs small.** Only the operations in `operations` get a template; `getReport` of the credit-check service has none.
- **A cluster secret resolves only where it is named.** The template writes `camunda.secrets.CREDIT_CHECK_BASE_URL` straight into `url`. A separate `baseUrl` input with the secret, read by `url`, reached the connector unresolved in the process tests. This is observed, the Camunda docs do not say it.
- **The Process API is generated twice.** Before compiling, from the models as committed; after the sync, from the applied models. A changed job type therefore lands in the API in the same build, and the compiled classes catch up in the next one.
- **The workers keep their own `JOB_TYPE`.** Here the code is the source of the job type: code, template, model. Taking it from the generated `ServiceTasks` would turn that around.
- **A job worker's result is invisible to the model.** `SendContractWorker` returns `contractId`. Map it in an output mapping of the task, otherwise `process-undeclared-variable-read` reports the read at the end event.
- **Use `Double` for number inputs of a worker, not `BigDecimal`.** The template SDK expands a `BigDecimal` into its fields.
- **`@miragon/rules/worker-topic-naming` is off in both `.bpmnlintrc`,** because the REST connector's job type `io.camunda:http-json:1` is fixed and `element-template-applied` checks every own job type.
- **Jackson stays on 2.22.** The FEEL engine of the connector SDK rejects newer Jackson.
- **The spec proves documentation, not behaviour.** Only a test against the real API shows that the service returns a documented field.
- **Demo only:** the workers only log, and no stack is included. The process tests are the way to run it.

## Variations

- **Camunda's `element-template-generator-maven-plugin`** generates worker templates too, but needs every class listed in the POM and the Connector SDK interfaces on the worker. Choose it if your workers are connectors already.
- **An embedded connector runtime in the application** (`spring-boot-starter-camunda-connectors`) runs the REST tasks without the connectors of the cluster. Then the application owns the secrets and becomes a process application again.
- **`c8ctl element-template` instead of the sync** applies templates without a tool of your own. The sync here writes exactly what the modeler writes and reports drift with `--check`.
- **Contract tests against a sandbox of the service** (Pact, Schemathesis) complement the stub validation when the vendor offers one. They test the API; this recipe tests your models against the API docs.
