# camunda8-camunda-forms-backend-validation

You render Camunda Forms in your own application instead of Camunda Tasklist, so every submission goes through your backend before it reaches the engine. The browser validates with form-js, but the engine accepts whatever is sent, and validation rules rebuilt by hand for every endpoint drift away from the forms: a renamed option even keeps the model valid while every instance silently takes the gateway's default flow. This recipe generates the backend validation layer and typed classes from the `.form` files, so you change a form in exactly one place, the backend accepts exactly what form-js accepts, and a form change that would break the process breaks the build.

**Serves:** teams that embed Camunda 8 user tasks with Camunda Forms into their own application.

![Carl, a credit officer, has the user task Check credit rating open in MiraVelo's back office: bike model and monthly rate are read-only, the decision is set to approve](images/tasklist.png)

## Ingredients

| Component | Version |
| --- | --- |
| Camunda 8 | 8.10.13 |
| Java | 21 |
| Spring Boot | 4.2.0 |
| FEEL engine (`org.camunda.feel:feel-engine`) | 1.22.1 |
| [bpmn-to-code](https://github.com/Miragon/bpmn-to-code) | 7.2.1 |
| [form-js viewer](https://github.com/bpmn-io/form-js) | 2.2.0 |
| React / TypeScript | 19.3.1 / 5.9.3 |
| [openapi-typescript](https://openapi-ts.dev) / openapi-fetch | 7.13.0 / 0.17.0 |
| Node.js (downloaded by the build) / Playwright | 26.13.0 / 1.65.1 |

You need Docker or Podman with Compose. `./e2e.sh` also needs Node.js 20 or later on your machine. Versions are pinned in [`pom.xml`](pom.xml), [`example/frontend/package.json`](example/frontend/package.json), [`example/e2e/package.json`](example/e2e/package.json) and [`stack/docker-compose.yml`](stack/docker-compose.yml). The `.npmrc` in both npm folders makes npm install no package version younger than 7 days.

## How it works

### The process

MiraVelo leases bikes to employees. A sales person enters a leasing application, a credit officer checks the credit rating, and the process sends a contract or a rejection.

![The BPMN process Leasing application: Application received, user task Check credit rating, gateway Solvent? with yes to Send contract and no to Send rejection](images/leasing-application.png)

- [`leasing-application.bpmn`](example/backend/src/main/resources/bpmn/leasing-application.bpmn) links two forms by id (`bindingType="deployment"`): [`Form_LeasingApplication`](example/backend/src/main/resources/bpmn/Form_LeasingApplication.form) on the start event, [`Form_CheckCreditRating`](example/backend/src/main/resources/bpmn/Form_CheckCreditRating.form) on the user task.
- The user task has the candidate group `credit-officer`.
- The gateway `Solvent?` takes `=creditDecision = "approve"`, otherwise its default flow to the rejection.

### The components

![The components in production: the browser runs the React app with the form-js viewer behind nginx; the backend serves the task and application API, the FormDispatcher validates a submission and answers 400 before Camunda sees it, the form handlers map the generated record to the domain; the backend searches, assigns and completes user tasks in Camunda, starts instances with a business id and runs the job workers](images/components.excalidraw.png)

### At build time

```mermaid
flowchart LR
    form[".form files"] --> gen
    bpmn[".bpmn model"] --> gen
    bpmn --> b2c["bpmn-to-code"]
    subgraph gen["camunda-forms-backend-validation-generator"]
        direction TB
        check["gateway check"]
        lock["lock check at verify"]
    end
    gen --> contracts["CheckCreditRatingForm<br/>CheckCreditRatingSubmission"]
    b2c --> processApi["LeasingApplicationProcessApi<br/>ServiceTasks"]
    contracts --> code["handlers, compiler, tests"]
    processApi --> code
    code --> spec["openapi.json<br/>(OpenApiSpecTest)"]
    spec --> client["api.ts<br/>(openapi-typescript)"]
    client --> typecheck["frontend type check"]
```

Every arrow is a step of `./mvnw -B verify`. Each check stops the build:

| Check | Fails when | Phase |
| --- | --- | --- |
| Supported components | a form uses a feature the generator does not support (listed below) | `generate-sources` |
| Gateway check | a condition compares an option field with a value its form does not offer | `generate-sources` |
| Generated enums and constants | code or a test uses a key or option the form no longer has | `compile` |
| Process API | code or a test uses a process id, element id or job type the model no longer has | `compile` |
| [`FormHandlerCoverageTest`](example/backend/src/test/java/io/miragon/miravelo/leasing/adapter/inbound/forms/FormHandlerCoverageTest.java) | an element with a form has no handler, or a candidate group is no [`Role`](example/backend/src/main/java/io/miragon/miravelo/leasing/config/Role.java) | `test` |
| Frontend type check | a record of the backend API changed and the frontend still uses the old shape | `prepare-package` |
| Lock ([`contracts.lock.json`](example/backend/contracts.lock.json)) | keys, types, required, read-only or option values of a form changed; labels and layout do not count | `verify` |

The generator supports textfield, textarea, number, checkbox, radio and select with listed string values, datetime with the subtype date, and static components. Groups, dynamic lists, `valuesKey`, `valuesExpression`, `disabled`, FEEL in validations or `readonly`, dotted or duplicate keys and option values that are no strings stop the build: the contract is never weaker than the form.

The lock holds one SHA-256 per form. The contract classes, `openapi.json` and `api.ts` are generated into `target/` and `src/generated/` and are not committed. The Process API is committed, like in the other recipes of this repository.

### At run time

```mermaid
sequenceDiagram
    participant Browser as Browser (form-js)
    participant Api as TaskController
    participant Tasks as TaskService
    participant Dispatcher as FormDispatcher
    participant Validator as FormSubmissionValidator
    participant Handler as CheckCreditRatingFormHandler
    participant Camunda

    Browser->>Api: GET /api/tasks/{key}/form
    Api->>Tasks: visibleTask(key, candidate groups of the user's roles)
    Tasks->>Camunda: task, linked form id, variables
    alt task of another role, or no open task
        Api-->>Browser: 404
    else visible
        Api-->>Browser: schema from the classpath, values of the form's keys
    end
    Browser->>Api: POST /api/tasks/{key}/form with the values
    Api->>Tasks: visibleTask (same check)
    Api->>Dispatcher: submit(element, deployed form id, values, variables)
    Dispatcher->>Dispatcher: handler of the element, deployed form = its contract?
    Dispatcher->>Validator: validate(definition, values, variables)
    alt violations
        Api-->>Browser: 400 with violations [{field, code, params}]
    else valid
        Dispatcher->>Handler: CheckCreditRatingSubmission
        Handler->>Camunda: assign and complete the user task
        Api-->>Browser: 204
    end
```

- The element the engine reports for the task picks the handler; the browser never names it.
- A task of another role answers 404, decided in [`TaskService`](example/backend/src/main/java/io/miragon/miravelo/leasing/application/service/TaskService.java), so a task key reveals nothing.
- A deployed form other than the handler's contract answers 409.
- Only sales people may start applications: `/api/applications` needs the role `SALES`.

Starting an application writes to two systems, the backend's store and Camunda. [`LeasingApplicationService`](example/backend/src/main/java/io/miragon/miravelo/leasing/application/service/LeasingApplicationService.java) therefore stores the application first, under an `ApplicationId` it generates, and starts the process with that id as business id:

| Start | Result |
| --- | --- |
| Camunda answers with the instance | the application keeps the key |
| Camunda refuses (4xx) | the application is removed again, the browser gets 502 |
| No answer, a timeout | the start is repeated once with the same business id; `409 ALREADY_EXISTS` means the first one went through |
| Still unclear | the application stays `SUBMITTED` and finds its instance by business id the next time it is listed |

### Folders

| Folder | What it does |
| --- | --- |
| [`tool/camunda-forms-backend-validation-generator`](tool/camunda-forms-backend-validation-generator) | CLI with `generate`, `verify-lock` and `update-lock`. The backend build runs it from the reactor with `exec-maven-plugin`. |
| [`tool/camunda-forms-backend-validation-runtime`](tool/camunda-forms-backend-validation-runtime) | What the generated code runs on: validator, dispatcher, handler interface, coverage check. No Spring. |
| [`example/backend`](example/backend) | Spring Boot back office: models and forms, lock, handlers, task API, job workers, Process API, tests. |
| [`example/frontend`](example/frontend) | React and Vite. Renders whatever schema the backend sends with form-js and knows no form field. |
| [`example/e2e`](example/e2e) | Playwright, one browser context per user. |
| [`stack`](stack) | Camunda on H2, the backend jar, nginx serving the frontend and proxying `/api/`. |

### The generated contract

For `Form_CheckCreditRating` the generator writes a class with the form id, one constant per key, one enum per option field and the definition the validator checks against, plus a record of what a user submits (shortened). Form ids and keys are the runtime's value types `FormId` and `FieldKey`, not strings:

```java
public final class CheckCreditRatingForm {
    public static final FormId FORM_ID = new FormId("Form_CheckCreditRating");
    public static final FieldKey CREDIT_DECISION = new FieldKey("creditDecision");
    public static final FieldKey REJECTION_REASON = new FieldKey("rejectionReason");
    public static final FormDefinition DEFINITION = ...;
    public static final RegisteredForm<CheckCreditRatingSubmission> CONTRACT = ...;

    public enum CreditDecision { APPROVE("approve"), REJECT("reject"); ... }
}

public record CheckCreditRatingSubmission(CheckCreditRatingForm.CreditDecision creditDecision, String rejectionReason)
        implements FormSubmission { ... toVariables() ... }
```

`toVariables()` is the boundary to the engine: only the adapters that talk to Camunda use it.

[`CheckCreditRatingFormHandler`](example/backend/src/main/java/io/miragon/miravelo/leasing/adapter/inbound/forms/CheckCreditRatingFormHandler.java) names its element from the Process API and its `CONTRACT`, and switches exhaustively over the generated `CreditDecision` to build the domain's `CreditDecision`:

```java
public static final FormElement ELEMENT = new FormElement(
        new ProcessId(LeasingApplicationProcessApi.PROCESS_ID.getValue()),
        new ElementId(UserTaskCheckCreditRating.ELEMENT_ID));
...
final CreditDecision decision = switch (submission.creditDecision()) {
    case APPROVE -> new CreditDecision.Approved();
    case REJECT -> new CreditDecision.Rejected(new RejectionReason(submission.rejectionReason()));
};
creditCheck.decide(task.taskKey(), task.user(), decision);
```

Domain, services and ports work with value objects only (`TaskKey`, `UserName`, `CandidateGroup`, `BikeModel`, `LeaseTerm`, `MonthlyRate`, `CreditDecision`, `ApplicationOutcome`, ...), never with variable maps. [`ProcessVariables`](example/backend/src/main/java/io/miragon/miravelo/leasing/adapter/outbound/camunda/ProcessVariables.java) maps between them and the variables of the process: start variables with the generated `FieldKey` constants, the completion of the credit check with the generated `CheckCreditRatingSubmission`, the outcome from the status the job workers write.

### The validator

[`FormSubmissionValidator`](tool/camunda-forms-backend-validation-runtime/src/main/java/io/miragon/miravelo/formsbackendvalidation/runtime/validation/FormSubmissionValidator.java) mirrors form-js 2.2.0 and is stricter where a browser could cheat. Each violation has a `code`, which the 400 answer carries.

| Rule | form-js 2.2.0 in the browser | Backend (`code`) |
| --- | --- | --- |
| Required | `null`, `undefined`, `""`, `[]` and an unchecked checkbox are empty | `null`, `""`, `false` and `[]` are empty (`required`) |
| `minLength`, `maxLength` | on the trimmed value | on the trimmed value (`minLength`, `maxLength`) |
| `min`, `max` | compared as decimals | compared as decimals (`min`, `max`) |
| `pattern` | `RegExp.test`: a match anywhere in the value | a match anywhere in the value (`pattern`) |
| Type | a number field rejects `NaN` | number, boolean for a checkbox, ISO date for a date, text otherwise (`invalidType`) |
| Option value | not checked; the form offers only its options | must be one of the options (`invalidOption`, with `allowed`) |
| Hidden field | hide condition evaluated with feelin; only `true` hides; neither validated nor submitted | hide condition evaluated with the FEEL engine of Zeebe over the task variables plus the submitted editable values; only `true` hides; a submitted value is rejected (`hidden`) |
| Read-only field | submitted with the form | neither validated nor written; it cannot change a hide condition |
| Unknown key | submits only the keys of its fields | rejected (`unknown`) |

### Who sees what

The task list searches open user tasks per candidate group of the user's roles. The password of each demo user is the user name.

| User | Role | Candidate group | Sees |
| --- | --- | --- | --- |
| `sarah` | `SALES` | `sales` | "New application" and "My applications" with the outcome of each |
| `carl` | `CREDIT_OFFICER` | `credit-officer` | the task "Check credit rating" of every application |
| `nina` | none | none | no task; every task key is 404 for her |

**sarah** follows her applications. One was rejected with a reason, one got its contract:

![Sarah's My applications: a Gravel bike with status Contract sent, a Cargo bike Long John with status Rejected and the reason The employer does not take part in bike leasing.](images/sarah-applications.png)

**carl** sees the open credit checks:

![Carl's task list with one open task Check credit rating and the button Open](images/carl-tasks.png)

**nina** has no role and sees no task:

![Nina's task list with the message No open tasks for your roles.](images/nina-tasks.png)

## Cook it

From this folder, build, then start Camunda, the backend and the web server:

```bash
./mvnw -B verify
docker compose -f stack/docker-compose.yml up -d --wait
```

Open <http://localhost:3000>.

1. Sign in as `sarah` and submit a new application.
2. Sign in as `carl` in another browser, open "Check credit rating", choose "Reject the application" and submit without a reason. form-js marks the field and does not submit:

   ![Carl's form Check credit rating with Reject the application chosen and the empty field Reason for the rejection marked Field is required.](images/carl-reason-required.png)

3. Enter a reason and submit. `sarah`'s "My applications" shows "Rejected" with the reason.
4. Operate at <http://localhost:8080/operate> (`demo` / `demo`) shows the instance.

Stop the stack with `docker compose -f stack/docker-compose.yml down -v`.

### Break the contract

Rename the option value `approve` to `approved` in [`Form_CheckCreditRating.form`](example/backend/src/main/resources/bpmn/Form_CheckCreditRating.form) and run `./mvnw -B verify`. The gateway check stops the build:

```
Gateway conditions compare values their forms do not offer:
  - leasing-application.bpmn, flow flow_solvent: the condition compares creditDecision with "approve", which is no option of Form_CheckCreditRating (allowed: "approved", "reject")
```

Change the gateway condition to `"approved"` too. Now the compiler stops at the users of the old enum constant: the `switch` in `CheckCreditRatingFormHandler` and the mapping in `ProcessVariables`, then `LeasingApplicationProcessTest` and `ProcessVariablesTest`. Fix them, and the lock names the form:

```
The form contracts differ from .../contracts.lock.json:
  - Form_CheckCreditRating: contract changed
```

Undo the changes.

## Taste test

`./mvnw -B verify` needs Docker or Podman, but no running stack:

| Test | What it proves |
| --- | --- |
| [`RenameProofTest`](tool/camunda-forms-backend-validation-generator/src/test/java/io/miragon/miravelo/formsbackendvalidation/generator/RenameProofTest.java) | A renamed option in a fixture fails the lock check, the gateway check and the compilation of a class that uses the enum constant. Golden-file, lock, CLI, gateway and reader tests (one per rejected form feature) complete the generator. |
| [`FormSubmissionValidatorTest`](tool/camunda-forms-backend-validation-runtime/src/test/java/io/miragon/miravelo/formsbackendvalidation/runtime/FormSubmissionValidatorTest.java) | Each rule of the validator table. |
| [`LeasingApplicationProcessTest`](example/backend/src/test/java/io/miragon/miravelo/leasing/process/LeasingApplicationProcessTest.java) | Approve and reject on Camunda in a container, completed with the generated records' `toVariables()` after the validator accepted them. A third test shows what the contract prevents: without a decision, the engine takes the default flow. Two more go through the backend's adapters: a repeated start of one application creates one instance, and a rejection from a domain `CreditDecision` comes back as the outcome with its reason. Ids come from the Process API. |
| [`ProcessVariablesTest`](example/backend/src/test/java/io/miragon/miravelo/leasing/adapter/outbound/camunda/ProcessVariablesTest.java) | The variables the backend sends for a start and a decision pass the validator of their form, and the outcome is read from the workers' status. |
| [`TaskApiTest`](example/backend/src/test/java/io/miragon/miravelo/leasing/adapter/inbound/rest/TaskApiTest.java), [`ApplicationApiTest`](example/backend/src/test/java/io/miragon/miravelo/leasing/adapter/inbound/rest/ApplicationApiTest.java) | `sarah` and `nina` get 404, 401 without a session, 403 without a CSRF token, the violations of a 400, read-only values are dropped, only sales people apply. |
| `FormHandlerCoverageTest` | Every element with a form has its handler, every candidate group is a `Role`. |
| Frontend | Type check against the generated client, and vitest with MSW: CSRF header, violation messages, the task list dropping completed tasks. form-js rendering is covered by Playwright only. |

`./e2e.sh` builds, starts the stack and runs [`leasing.spec.ts`](example/e2e/test/leasing.spec.ts) in Chromium with one browser context per user:

1. `sarah` applies. `carl` chooses reject without a reason: form-js refuses, and a direct POST gets the violation `rejectionReason: required`. He rejects with a reason, and `sarah` sees "Rejected" with it.
2. A second application: `nina` sees no task and gets 404 for its key, `sarah` gets 404 too, a value the form does not offer gets 400. `carl` approves, and `sarah` sees "Contract sent".

`KEEP_STACK=1` leaves the stack running. `UPDATE_SCREENSHOT=1 ./e2e.sh` takes every screenshot of this README again; [`back-office.ts`](example/e2e/test/back-office.ts) lists them in `SCREENSHOTS`.

## Take it home

1. Copy `tool/camunda-forms-backend-validation-generator` and `tool/camunda-forms-backend-validation-runtime` into your build and rename their packages.
2. In the module with your `.form` and `.bpmn` files, copy the plugin configuration of [`example/backend/pom.xml`](example/backend/pom.xml): `bpmn-to-code-maven`, `exec-maven-plugin` and `build-helper-maven-plugin`. Set your packages, then run `./mvnw verify -Dcamunda-forms-backend-validation.update-lock` once to write the lock.
3. Write one `FormHandler` per start event or user task with a form, register them in a `FormDispatcher` per kind ([`FormDispatcherConfiguration`](example/backend/src/main/java/io/miragon/miravelo/leasing/adapter/inbound/forms/FormDispatcherConfiguration.java)), and copy `FormHandlerCoverageTest`.
4. Check that the task belongs to one of the user's candidate groups, then route every submission through `FormDispatcher.submit`.
5. In tests, complete tasks with the generated records and the validator, never with string maps.

| Setting | Default | Meaning |
| --- | --- | --- |
| `camunda-forms-backend-validation.package` | `io.miragon.miravelo.leasing.forms` | package of the generated contracts |
| `packagePath` of `bpmn-to-code-maven` | `io.miragon.miravelo.leasing.adapter.process` | package of the Process API |
| `bpmn.dir` | `src/main/resources/bpmn` | folder with the forms and models; also the classpath folder the forms are read from |
| `camunda-forms-backend-validation.lock` | `contracts.lock.json` | the lock file |
| `-Dcamunda-forms-backend-validation.update-lock` | unset | `verify` writes the lock instead of checking it |
| `CAMUNDA_REST_ADDRESS`, `CAMUNDA_GRPC_ADDRESS` | `http://localhost:8080`, `http://localhost:26500` | the Camunda cluster |
| `SERVER_PORT` | `8081` | port of the backend |
| `OPENAPI_DOCS_ENABLED` | `false` | serve `/v3/api-docs` to signed-in users |

## Kitchen notes

- **Business id uniqueness is opt-in.** Without `camunda.process-instance-creation.business-id-uniqueness-enabled` ([docs](https://docs.camunda.io/docs/components/concepts/process-instance-creation/)) a repeated start creates a second instance. The stack sets it as `CAMUNDA_PROCESSINSTANCECREATION_BUSINESSIDUNIQUENESSENABLED`, the process test through `camunda.process-test.camunda-env-vars`. It holds only while the first instance is active.
- **The backend generates the id, so a browser retry is a new application.** A repeated POST after a lost answer gets a new `ApplicationId`. Let the frontend generate the id if you need that case covered too.
- **The engine accepts any completion.** Camunda does not check variables against the form, and a missing value takes the default flow. Make the backend the only client that completes these tasks.
- **The validator mirrors form-js 2.x, not a specification.** Its rules follow the source of `@bpmn-io/form-js-viewer` 2.2.0 (`runPresetValidation`, `ConditionChecker`), which can change in any release. On every upgrade of `@bpmn-io/form-js-viewer`, check the rules of the validator table and adapt `FormSubmissionValidatorTest` first.
- **Hide conditions run on two FEEL engines.** form-js uses feelin, the validator the FEEL engine of Zeebe. They agree for a field compared with a literal; keep conditions that simple.
- **The lock knows that a contract changed, not how.** It stores hashes. Read the form diff next to the lock diff in review.
- **Camunda's task search lags behind a completion.** A completed task stays in the search for a moment. The frontend drops the tasks it completed, and the end-to-end test polls.
- **Spring Security replaces the CSRF token at sign-in.** The frontend calls `GET /api/me` before its first POST and again after the login; `CsrfCookieFilter` writes the cookie on every response, also on a 401.
- **TypeScript stays on 5.9.** openapi-typescript needs the compiler API of TypeScript 5.
- **Camunda offers user task authorizations.** With authorizations on, Camunda itself restricts who reads and completes user tasks. Filtering by candidate group in your backend, as here, fits when your users never talk to Camunda directly and the backend uses one technical client.
- **Demo only:** the in-memory users with `{noop}` passwords, the applications kept in memory, H2 as Camunda's secondary storage and the unprotected Camunda API. Use your identity provider and secure the engine API.

## Variations

| Instead of | You could | Better when |
| --- | --- | --- |
| Validating in the backend's API | A job worker for the user task listener event `completing` that denies a completion which breaks the contract | Other clients (Tasklist, scripts) complete the same tasks. It cannot answer the browser with field violations, so keep the backend check for the UI. |
| Embedding the forms | Camunda Tasklist with user task authorizations | Your users can work in Tasklist. Keep the generator, the gateway check and the lock: they protect tests and gateway conditions either way. |
