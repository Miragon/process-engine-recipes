# Architecture

Several process applications run their processes on one Camunda 8.10 cluster, and one tasklist shows the user tasks of all of them. The task manager sits in between: it sees every user task through a global user task listener, keeps a projection for the tasklist and forwards forms and completions to the application that owns the task. The [README](../README.md) explains how to run it.

![The tasklist calls only the task manager; the task manager sees every user task through a global listener and forwards forms and completions to the applications, whose commands go to Camunda through an outbox](../images/overview.png)

| Component | Owns |
| --- | --- |
| Camunda 8.10 (`:8080`) with Elasticsearch | process and user task state, variables; Operate at `/operate` |
| Task manager (`:8090`) | the task projection, the tasklist API `/api`, routing to the applications |
| Process applications: order (`:8081`), payment (`:8082`) | their processes, data, forms, validation and completion |
| Tasklist (nginx, `:3000`) | the UI; it talks only to the task manager |
| PostgreSQL | one database per service |

## What the task manager knows about an application

This is all it needs; the rest stays with the application:

| What | From | For |
| --- | --- | --- |
| Domain, label, base URL, token | registry `taskmanager.applications.<domain>` | routing, display, authentication |
| Keys, state, assignee, candidates, priority, dates | every listener job | projection, filters, permissions |
| `businessId`, for example the order number | the create command of the instance | search, the `TaskContext` |
| Task header `domain` (else the process ID) | the model | which application owns the task |
| `externalReference` `<form>@<version>` | the model | which form to ask for |
| Names of the task and the process | the BPMN XML, cached per definition | display |
| Variable `subject` | the process, before the first user task | one line in the list |

The applications declare no listener and never call the task manager.

## Contract of a process application

```xml
<bpmn:userTask id="userTask_checkOrder" name="Check order">
  <bpmn:extensionElements>
    <zeebe:userTask />
    <zeebe:formDefinition externalReference="check-order@1" />
    <zeebe:assignmentDefinition candidateGroups="sales" />
    <zeebe:taskHeaders><zeebe:header key="domain" value="order" /></zeebe:taskHeaders>
  </bpmn:extensionElements>
</bpmn:userTask>
```

Each application serves the provider API `/tasklist/v1` and checks the task manager's bearer token. The module `tasklist-contract` implements it: `@EnableTasklistProvider` and one `TaskFormHandler` per form version.

![A process application: the provider API of tasklist-contract in front of one handler per form version, its own REST API and job workers; behind them its database with an outbox, which sends the commands through the Process Engine API to Camunda, and the payment API](../images/process-application.png)

| Call | Body → answer |
| --- | --- |
| `POST /tasklist/v1/tasks/{key}/form` | `TaskContext` → `FormView`: `json-forms` with schema and data, or `html` for the micro-frontend |
| `POST /tasklist/v1/tasks/{key}/draft` | `{context, data}` → `204`; `405` if the form keeps no drafts |
| `POST /tasklist/v1/tasks/{key}/completion` | `{context, data}` → `202`: stored, the task closes next; `204`: the task is completed |
| `GET /tasklist/v1/start-forms` | → `[{id, formRef, label, description}]` |
| `POST /tasklist/v1/start-forms/{id}/form`, `…/submission` | `{user}` → `FormView`; `{user, data}` → `201 {businessId}` |
| `GET /tasklist/v1/forms/{formRef}/frame` | → the micro-frontend bundle with its own content security policy |

- **`TaskContext`** comes from the projection and the signed-in user, never from the browser: keys, `formRef`, `businessId`, state, assignee, candidate groups and `user {id, groups}`. The application loads its entities by business ID and binds only the fields the form may change.
- **Completion** belongs to the application: it validates against its own data, stores its change together with the command that completes the user task, and answers `202`. A refusal (`409`, `422`) stores nothing. An application that stores nothing of its own, or whose engine shares its transaction, may complete the task within the request and answer `204`.
- **Engine access** goes through the [Process Engine API](https://github.com/bpm-crafters/process-engine-api) 1.8: `StartProcessApi`, `CorrelationApi`, service tasks with `TaskSubscriptionApi` and `ServiceTaskCompletionApi`, user tasks with `UserTaskCompletionApi` and `completeUserTask` from `tasklist-contract`. Only the package `engine.camunda` knows Camunda: it wires the core of the C8 adapter 2026.11.1 and adds a start that sets the business ID and recognizes a second one, messages with an ID, and job workers that close with their client.
- **Problems** are `application/problem+json` with a `code`: `BAD_REQUEST` (400), `UNAUTHORIZED` (401), `FORM_NOT_FOUND` (404), `DRAFT_NOT_SUPPORTED` (405), `TASK_NOT_ACTIVE` or `CONFLICT` (409), `VALIDATION_FAILED` (422). A `422` for invalid fields lists `errors: [{field, message}]` with dotted field paths.
- **Versions.** A form reference carries its version: an incompatible change adds `check-order@2`, and `@1` stays while instances use it. The provider API is versioned in its path, the [form protocol](../tasklist-contract/src/main/typescript/PROTOCOL.md) of HTML forms in its messages.

The services call each other over REST with OpenAPI ([`api/`](api)), never through Camunda: each correlates messages only into its own processes. The calling job worker retries `5xx` and timeouts with backoff (the order application also `408` and `429`) and raises an incident for every other answer.

### Commands to Camunda

Camunda takes no part in a transaction of the application's database. A command sent from inside one can reach Camunda although the commit fails, or get lost although it succeeds. So an application stores the command in the same transaction as the change it belongs to, and [namastack-outbox](https://github.com/namastack/namastack-outbox) sends it after the commit (`engine/EngineOutbox.kt`). An answer of Camunda can still get lost, so Camunda can get a command twice:

| Command | Stored with | What Camunda says the second time |
| --- | --- | --- |
| Start a process | the new order or payment | `409 ALREADY_EXISTS`, while the first instance is active |
| Send a message | the cancellation, the payment result | `409 ALREADY_EXISTS`, for 7 days: the message ID is the ID of the outbox record |
| Complete a user task | the decision, the prepared delivery | `404 NOT_FOUND`, the task is gone |

- **Unique business IDs** are what makes a second start fail. The setting is off by default: `camunda.process-instance-creation.business-id-uniqueness-enabled`, in SaaS *Enable business ID uniqueness*. It holds for [every process of the cluster](https://docs.camunda.io/docs/components/concepts/process-instance-creation/): none can start a second instance with the business ID of an active one anymore (instances that a call activity creates do not count), and a running instance can no longer be given one. Agree on it with the other teams.
- **Repeating.** The outbox looks for commands 200 ms after its last run has ended. A failed one goes out again after 1 s, 2 s and so on up to a minute, for about a day, so an outage of Camunda needs nobody. Every failed attempt is a warning in the log.
- **Order.** The commands of one business ID go out in the order they were stored, each after the one before has arrived. Those of different business IDs go out side by side, four at a time, so of two orders the later one can start first. The next run waits for the slowest: a completion that Camunda holds for 15 s also holds up the new commands of other orders. A message can still be faster than its process; Camunda keeps it for 7 days.
- **The data is ahead of the process:** an order awaits its payment while *Check order* is still open. So the application decides with its own status whether a change still counts, a form turns read-only with that status, and a worker may find its result stored already.
- **Health.** While Camunda is down, `/actuator/health` of an application answers `503`, although it still accepts completions. Point a readiness probe at `/actuator/health/readiness`, which stays `200`.
- **A command that fails for good** stays `FAILED`, after the last attempt or at once if a listener denied the completion. The log has an error with its record, the later commands of its business ID wait, and the task stays open; the user is not told. Fix the cause and send it again, or delete the row to drop it:

  ```sql
  UPDATE outbox_record SET status = 'NEW', failure_count = 0, next_retry_at = now()
  WHERE status = 'FAILED' AND record_key = 'ORD-1001';
  ```

- **A task that is gone** counts as completed. If it was gone at the first attempt, for example after a process instance modification, the log has a warning.
- **Class names are stored** with the commands. Let the outbox drain before you rename, move or change one of these classes: a waiting command of an unknown class is never sent, and it pauses the whole outbox for 30 s again and again.

## Task manager

![The task manager: controllers for the tasklist, the listener worker and the reconciler; services; adapters to the applications, PostgreSQL and Camunda](../images/taskmanager.png)

- **Global user task listener** `taskmanager-projection`: all events, after the listeners of the models, lowest priority, 10 retries with growing backoff, then an incident. The task manager registers it at startup and reports `DOWN` until then; the listener's handler only writes the projection.
- **Projection** `user_task` with the history `user_task_event`. Each listener event is one upsert guarded by `last_job_key`: redeliveries and late jobs change nothing, and a task the listener closed never reopens; the next listener event corrects one the reconciler closed. Apart from `subject` and the business ID, no variables, form or domain data are stored.
- **Tasklist API** `/api` ([OpenAPI](api/taskmanager.json)): tasks with filters and facets, claim, unclaim, update, form, draft, completion, start forms, frames, and server-sent events `task-changed {userTaskKey, state, domain}` without IDs to resume from. The user is `X-Demo-User`. Candidates claim and update (everyone, if the task names none); only the assignee unclaims, saves drafts and completes, and everyone else gets the form read-only. Claim, unclaim and update return after Camunda ran the listeners, so the projection is current when their answer arrives.
- **Camunda** stays a direct dependency of the task manager, in its package `camunda` behind the ports `TaskCommands`, `EngineUserTasks` and `ProcessModels`: the Process Engine API has no blocking listener with job keys, no claim and no search.
- **Reconciler**, every 30 s: closes tasks Camunda reports as closed, and after 30 min tasks its search no longer knows; once after startup it inserts tasks created before the listener existed; it fills in missing names and form references.

| Trigger | Listener event | Projection |
| --- | --- | --- |
| The process reaches the task | `creating` | `OPEN` |
| Claim, unclaim, update | `assigning`, `updating` | assignee, fields |
| The application completes it | `completing` | `COMPLETED` |
| Interrupting boundary event or event subprocess, instance canceled | `canceling` | `CANCELED` |
| Process instance modification | none | `CANCELED` by the reconciler |

Listeners block. A task stays in `CREATING`, `COMPLETING` and so on until the listener job is done, and an interrupting boundary event waits for `canceling`. So the projection changes before the process moves on (a modification reaches it only through the reconciler), and the task manager is on the critical path of every user task in the cluster: while it is down, transitions wait and commands answer `504` after 15 s and are applied later. Nothing is lost.

## Tasklist

- **One origin:** nginx serves the app under `default-src 'self'` and passes `/api` to the task manager.
- **Forms:** JSON forms are rendered with JSON Forms and validated by `@cfworker/json-schema`, which needs no generated code under that policy. HTML forms run in an iframe with `sandbox="allow-scripts"` and speak form protocol v1.
- **Answers:** `422` puts errors at the fields, `409` and `403` reload the task and its form, `202` locks the form until the task closes, and a form that answers `503` loads again after `Retry-After`; completions are never resent.

## Failure and consistency

| Situation | Behavior |
| --- | --- |
| Completion of a closed task | `409 TASK_NOT_ACTIVE` |
| Camunda slower than 15 s | Claims and updates answer `202` and are applied later; the outbox repeats a completion until the task is gone |
| Camunda is down | Completions, new orders, cancellations and payments are accepted and wait in the outbox; claims and updates fail |
| An application is down | `503` with `Retry-After`, projection unchanged |
| The form reference is not known yet | `503 SYNCING`; the model or the reconciler fills it in |

Camunda's search lags about a second behind; only the reconciler, the background load of BPMN XML and the form reference lookup read it.

## Decisions and limits

| Decision | Instead of |
| --- | --- |
| Camunda user tasks and one global listener: every event in order and before the process moves on, nothing to declare in the models, available in SaaS too | job-worker user tasks, an exporter, polling the search |
| A projection in the task manager's own database. It federates the tasks of several process applications, potentially of several engines, and leaves open how tasks are distributed, for example pushed to people instead of pulled by them. The price is that every user task waits for this database | Camunda's search on every request |
| An outbox in each application for its commands to Camunda. The change and the command are stored together or not at all, and an outage of Camunda holds up nobody who completes a task | Calling Camunda inside the transaction, which can complete a task and lose the decision, or keep the decision and leave the task open |
| Forms, validation and completion stay with the application | Camunda Forms rendered by the tasklist |
| The task manager is the browser's only backend, so the `TaskContext` comes only from it | forms loaded from each application |
| The Process Engine API in the applications; only `engine.camunda` knows Camunda | the Camunda client in every class |
| REST with OpenAPI between services | Camunda messages across services, Kafka |
| A static registry of applications | self-registration |

Limits:
- Every user task of the cluster passes the task manager, also those of processes that do not take part: in 8.10 a global listener cannot be limited to some processes.
- One worker thread handles the listener jobs of the whole cluster. A database outage of more than about 5 to 10 minutes turns the waiting jobs into incidents in every team's instances.
- The listener stays registered when the task manager stops. Delete it before you remove the task manager for good, or every user task waits.
- A command that failed for good shows only in the log and in the table `outbox_record`.
- No real authentication: demo users and static tokens.
- Server-sent events reach the clients of one task manager instance only.
- Single tenant: the listener worker takes only jobs of the default tenant (`camunda.client.worker.defaults.tenant-ids`), so with multi-tenancy the user tasks of other tenants wait in `CREATING`.
