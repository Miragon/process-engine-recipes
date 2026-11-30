# Testing a process with its real delegates

**The question:** how do I test a process together with the code behind its service tasks, not only the model?

**Recipe:** [`cibseven-embedded-process-tests`](../../recipes/cibseven/embedded-process-tests/README.md),
built and tested on CIB seven 2.2 with Java 21. This page has no code; the recipe has all of it.

## The problem

A common process test deploys the model, starts an instance and completes each service task by hand or with a
mock. It proves that the gateways and events lead where they should. It does not prove that the delegate behind
a service task reads the right variable, calls the right use case or writes the variable the next step needs.
That glue code is exactly what breaks when someone renames an element or a variable.

So the question is where to cut: what runs for real in the test, and what is replaced?

## Why engines behave this way

A Camunda 7 compatible engine can run **embedded** in the same JVM as the test `[S1]`; the recipe gives it an
in-memory database. Two properties of the engine make a step-by-step test possible:

- **The engine runs synchronously until a wait state.** When the test starts an instance, the engine executes
  everything up to the next point where the instance has to wait, inside the caller's thread `[S2]`.
- **Asynchronous continuations are jobs.** A service task marked as asynchronous is not executed right away;
  the engine stores a job for it. In production the job executor picks it up in the background. With the job
  executor switched off, the job waits until the test runs it `[S2]`.

Together this gives the test full control: it decides when each job runs, when a message arrives and when a
timer fires, and nothing happens in a background thread it would have to wait for. A deadline of three days
passes in milliseconds.

The terms delegate, job and wait state are explained in the blueprints'
[process engine foundations](https://github.com/Miragon/process-engine-blueprints/blob/main/docs/foundations/process-engine.md) and
[glossary](https://github.com/Miragon/process-engine-blueprints/blob/main/docs/foundations/glossary.md).

## What the recipe chooses

```mermaid
flowchart LR
    test["Process test<br/>runs jobs, sends messages"]
    engine["Embedded engine<br/>real model"]
    delegate["Real delegates<br/>and process adapter"]
    usecase["Use cases<br/>mocked"]
    test --> engine --> delegate --> usecase
```

- **Real:** the BPMN model, the engine, every delegate and the adapter that starts the process and completes
  user tasks.
- **Mocked:** the use cases behind the delegates. The test checks what the delegates passed to them.
- **Two styles for the same scenarios:** assertions on the engine's own test API inside a Spring Boot test, and
  behaviour-driven scenarios with JGiven on an in-memory engine without Spring. Each style exists with element
  ids as strings and with a process API generated from the model, so you can compare four combinations.

## Alternatives and what they cost

| Approach | You gain | You pay with | Choose it when |
|---|---|---|---|
| **Mock the delegates**, test the model only | the fastest tests, no application context | the glue code is untested | the model is the risk, for example many gateways and events, and delegates are trivial |
| **Real delegates, mocked use cases** (this recipe) | model and glue code are tested together | a test per path has to run each job explicitly; business logic and persistence stay outside | delegates map variables and errors, which is the usual case |
| **Everything real**, with database and outbound adapters | the whole slice is covered | slow tests, test data, and failures that are hard to locate | a few end-to-end scenarios on top, not for every path |
| **An engine-neutral test** through an abstraction such as the process-engine-api | tests do not name the engine | you depend on what the abstraction's test support covers | the code under test already uses that abstraction |

*This table is our assessment, not a measurement.*

## Limits of the recipe's setup

- **The job executor is off.** The tests say nothing about how jobs behave under the real executor: retries
  with back-off, parallel execution, optimistic locking.
- **The database is an in-memory H2.** Behaviour that depends on the production database is not covered.
- **Use cases are mocked.** A test that passes says the process calls the right use case with the right data,
  not that the use case is correct.
- **It needs an embedded engine.** The setup works for Camunda 7 compatible engines. Camunda 8 has no embedded
  engine `[S3]`; process tests there run against an engine started for the test, which this recipe does not
  show. Tests against a remote Camunda 7 compatible engine with external task workers are not covered either;
  a recipe for that is planned.

## Where to go next

- The solution: [`cibseven-embedded-process-tests`](../../recipes/cibseven/embedded-process-tests/README.md)
- The same kind of test inside a complete service: the
  [walkthrough](https://github.com/Miragon/process-engine-blueprints/blob/main/docs/walkthrough.md) of the blueprints
- Delegates and workers compared:
  [Architecture decisions](https://github.com/Miragon/process-engine-blueprints/blob/main/docs/foundations/architecture-decisions.md)
