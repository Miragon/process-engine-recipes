# AGENTS.md

Open this folder as the project. Build and test with `./mvnw -B verify`; it needs Docker or Podman, because Camunda Process Test starts Camunda in a container, and it downloads Node into `example/backend/target/node` for the frontend. `./e2e.sh` builds, starts `stack/docker-compose.yml` and runs Playwright; it needs Node.js on the machine. `./orca-setup.sh` prepares a fresh worktree. Versions live in `pom.xml` (Camunda, feel-engine, springdoc, bpmn-to-code, Node), `example/*/package.json` and `stack/docker-compose.yml`; keep `camunda/camunda` in the stack on `camunda.version` and `feel-engine.version` on the version Zeebe of that release uses.

## What lives where

| Path | What it is |
| --- | --- |
| `tool/camunda-forms-backend-validation-generator` | Java CLI with `generate`, `verify-lock`, `update-lock`. Reads every `.form` and `.bpmn` below the folder it gets, rejects whatever a contract cannot express, checks gateway conditions against form options, writes the contract classes and the lock. No Spring. |
| `tool/camunda-forms-backend-validation-runtime` | What the generated code runs on: contract types, `FormSubmissionValidator`, `FormDispatcher`, `FormHandler`, `FormLinks` and `FormHandlerCoverage`. No Spring. |
| `example/backend` | The Spring Boot back office: `src/main/resources/bpmn` (process and forms, deployed at start), `contracts.lock.json`, one hand-written handler per BPMN element with a form in `adapter/inbound/forms`, the task API in `adapter/inbound/rest`, the job workers, the Process API in `adapter/process`, the process tests. |
| `example/frontend` | React + Vite + form-js. Knows no form field; its API client is generated from the backend's OpenAPI spec. |
| `example/e2e` | Playwright against the running stack. |

The screenshots in `images/` come from the Playwright test: `UPDATE_SCREENSHOT=1 ./e2e.sh` takes them again, and `SCREENSHOTS` in `example/e2e/test/back-office.ts` lists their paths. Every screenshot is as wide as the viewport of `playwright.config.ts` and ends a small margin below the card of the page (`screenshot` there). `images/leasing-application.png` is the BPMN model rendered with the bpmn-js `NavigatedViewer` on white, cropped tight at device scale factor 2; render it again when the model changes.

## Generated, never edit, never commit

- `example/backend/target/generated-sources/camunda-forms-backend-validation/**` (`<Name>Form`, `<Name>Submission`, `GeneratedForms`): from the `.form` files at `generate-sources`.
- `example/backend/target/openapi.json`: written by `OpenApiSpecTest` in the test phase.
- `example/frontend/src/generated/api.ts`: generated from that spec at `prepare-package`; `example/frontend/dist`: the built app, served by nginx in the stack.

## Generated and committed, never edit

`example/backend/src/main/java/io/miragon/miravelo/leasing/adapter/process/` (`LeasingApplicationProcessApi`, `ServiceTasks`): the Process API that the bpmn-to-code Maven plugin generates from the `.bpmn` at `generate-sources` on every build. Commit it with the model. Handlers, job workers, `CamundaLeasingProcess` and the tests take the process id, element ids and job types from it. Form ids, keys and option values come from the form contracts; the Process API covers only the BPMN.

`./mvnw compile` works from this folder: the backend loads the generator from the reactor. Building `example/backend` alone needs `-am` (`./mvnw -pl example/backend -am ...`), because the generator and the runtime are not installed anywhere. `-DskipTests` breaks the frontend steps: without `OpenApiSpecTest` there is no spec. To build fast, run only that test: `-Dtest=OpenApiSpecTest -Dsurefire.failIfNoSpecifiedTests=false`.

## Changing a form or the process

- A form change that touches keys, types, required, read-only or option values fails `verify` at the lock. Check what it breaks (handlers, gateway conditions, process tests, running instances), then update the lock with `./mvnw -B verify -Dcamunda-forms-backend-validation.update-lock` and commit the lock with the form. Labels and layout keep the hash.
- Applications are stored before their process starts, with an `ApplicationId` as business id; keep business id uniqueness on in `stack/docker-compose.yml` and in `LeasingApplicationProcessTest`, otherwise a repeated start creates a second instance.
- A new start event or user task with a form needs its handler (`StartFormHandler` or `TaskFormHandler`, a `@Component` naming its element and the generated `CONTRACT`); `FormHandlerCoverageTest` fails until it exists. Every `candidateGroups` value must be a `Role`.
- Use only what the generator supports (textfield, textarea, number, checkbox, radio, select with listed string values, datetime with subtype date, plus static components). Groups, dynamic lists, `valuesKey`, `valuesExpression`, `disabled`, FEEL in validations or `readonly`, dotted or duplicate keys are hard errors on purpose; extend the generator, runtime and validator together instead of weakening the contract.
- In tests and code, use the generated constants and enums, never key, option, element id or job type strings.
- Change the models with the bpmn CLI (`npx -y @miragon/bpmn-cli@0.10.0`) or the Camunda Modeler. `scripts/lint-bpmn.sh recipes/camunda8/camunda-forms-backend-validation` from the repository root lints them with `.bpmnlintrc` (Miragon `strict` and `camunda-cloud-8-10`): keep it without findings.

## Rules of the backend

- A task of another role is 404, decided in `TaskService`, never with `@PreAuthorize`: the key of a task must reveal nothing.
- Every submission goes through `FormDispatcher.submit`: validator first, then the generated record, then the handler. Never complete a task with the raw request body, and never write read-only values.
- Domain, application services and ports take value objects (`domain/`, plus `FormId`, `FormElement` and the other value types of the runtime), never `long`, `String` or `BigDecimal` parameters or variable maps. Handlers, controllers and job workers map at the boundary; `ProcessVariables` maps between the domain and the process variables, with the generated `FieldKey` constants and submission records. `TaskVariables` carries the variables of a task to the form adapter unread. Value objects check only what always holds (not null, not empty, positive); the rules of a form stay in the form.
- The `FormSubmissionValidator` mirrors form-js 2.x. When upgrading `@bpmn-io/form-js-viewer`, re-check its rules (the validator table in `README.md`) and adapt `FormSubmissionValidatorTest` first.
- The task search is eventually consistent: the frontend drops tasks it completed, the e2e test polls.
- TypeScript stays on 5.9 in the frontend: openapi-typescript needs the compiler API of TypeScript 5.
