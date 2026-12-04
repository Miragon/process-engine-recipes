# FAQ

Short answers by problem. Each one links to the recipe that solves it and to the foundations in the
[process-engine-blueprints](https://github.com/Miragon/process-engine-blueprints/blob/main/docs/README.md). Where no recipe exists, the answer says so.

## How do I test a process together with its real delegates?

Run the model on an embedded engine inside the test, switch the job executor off and let the test run each job
itself. The real delegates execute, and only the use cases behind them are mocked.
Recipe: [`cibseven-embedded-process-tests`](../recipes/cibseven/embedded-process-tests/README.md).
Background: [Testing a process with its real delegates](concepts/embedded-process-tests.md).

## What does such a process test not cover?

The business logic behind the mocked use cases, the production database, and how jobs behave under the real job
executor. See [the limits](concepts/embedded-process-tests.md#limits-of-the-recipes-setup).

## How do other systems get process events?

Let an engine plugin add a history event handler and publish from there, after the transaction has committed.
Recipe: [`cibseven-engine-plugin-history-events`](../recipes/cibseven/engine-plugin-history-events/README.md).
Background: [Sending process events to other systems](concepts/engine-plugin-history-events.md).

## Can a process event get lost?

With publish-after-commit, yes: if the send fails after the commit, the event is gone. If consumers must see
every event, write it to an outbox table in the same transaction and accept duplicates instead. See
[the three options](concepts/engine-plugin-history-events.md#why-engines-behave-this-way).

## How do users sign in to the Camunda 7 web applications with our identity provider?

Replace the form login with OAuth2/OIDC and admit only users with a configured role.
Recipe: [`camunda7-cockpit-sso`](../recipes/camunda7/cockpit-sso/README.md). No background page yet.

## How does support see the processes of several services in one place?

Deploy one CIB seven web client next to the services and let it switch between their engines.
Recipe: [`cibseven-multi-engine-cockpit`](../recipes/cibseven/multi-engine-cockpit/README.md). No background
page yet. Whether each service should have its own engine at all is an architecture question:
[Architecture decisions](https://github.com/Miragon/process-engine-blueprints/blob/main/docs/foundations/architecture-decisions.md).

## Which form type do I use for a user task?

The recipe runs the four form types of the Modeler side by side and shows what the engine stores and who
renders each. Recipe: [`cibseven-user-task-forms`](../recipes/cibseven/user-task-forms/README.md). No
background page yet.

## How do several process applications on Camunda 8 share one tasklist?

A task manager collects every user task of the cluster, and one tasklist shows the forms the applications
provide. Recipe: [`camunda8-external-tasklist`](../recipes/camunda8/external-tasklist/README.md). No
background page yet.

## Is there a recipe for timers, error handling or migration?

No. There is no recipe yet for timers and deadlines, error handling and retries, process versioning and
migration, or process tests against a remote engine. Meanwhile:

- The blueprints' process contains timers, a BPMN error, compensation and an incident demo in a complete
  service; start with their [walkthrough](https://github.com/Miragon/process-engine-blueprints/blob/main/docs/walkthrough.md).
- What happens when a step fails is answered in the blueprints' [FAQ](https://github.com/Miragon/process-engine-blueprints/blob/main/docs/faq.md).

## What is a delegate, a worker, a wait state?

See the blueprints' [glossary](https://github.com/Miragon/process-engine-blueprints/blob/main/docs/foundations/glossary.md) and
[A process engine in 10 minutes](https://github.com/Miragon/process-engine-blueprints/blob/main/docs/foundations/process-engine.md).
