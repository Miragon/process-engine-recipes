# What do you want to solve?

Each recipe solves one concrete process-engine problem in working code. This page helps you find yours, and the
background pages explain why the problem exists, how the recipe approaches it and which alternatives there are.

![Six recipes in four problem areas: testing, integration, human tasks and operations](images/recipes-by-problem.svg)

New to process engines? The foundations (what an engine does, embedded and remote, delegates and workers, a
glossary) live with the
[process-engine-blueprints](https://github.com/Miragon/process-engine-blueprints/blob/main/docs/README.md).
The pages here link to them and explain only what a recipe needs.

## Recipes by problem

Only recipes that exist are listed. Engine versions are the ones each recipe was built and tested for.

### Testing

| Your question | Recipe | Engine | Background |
|---|---|---|---|
| How do I test a process together with its real delegates, not only the model? | [`cibseven-embedded-process-tests`](../recipes/cibseven/embedded-process-tests/README.md) | CIB seven 2.2 | [Testing a process with its real delegates](concepts/embedded-process-tests.md) |

### Integration

| Your question | Recipe | Engine | Background |
|---|---|---|---|
| How do other systems learn that a process started, a task completed or a process ended? | [`cibseven-engine-plugin-history-events`](../recipes/cibseven/engine-plugin-history-events/README.md) | CIB seven 2.2 | [Sending process events to other systems](concepts/engine-plugin-history-events.md) |

### Human tasks

| Your question | Recipe | Engine | Background |
|---|---|---|---|
| Which form type do I pick for a user task, and who renders it? | [`cibseven-user-task-forms`](../recipes/cibseven/user-task-forms/README.md) | CIB seven 2.2 | not written yet |
| How do several process applications on one Camunda 8 cluster share one tasklist and keep their own forms? | [`camunda8-external-tasklist`](../recipes/camunda8/external-tasklist/README.md) | Camunda 8.10 | not written yet |

### Operations

| Your question | Recipe | Engine | Background |
|---|---|---|---|
| How do users sign in to Cockpit, Tasklist and Admin with our identity provider? | [`camunda7-cockpit-sso`](../recipes/camunda7/cockpit-sso/README.md) | Camunda 7.24 | not written yet |
| How does support operate the engines of several services from one cockpit? | [`cibseven-multi-engine-cockpit`](../recipes/cibseven/multi-engine-cockpit/README.md) | CIB seven 2.2 | not written yet |

## What is not here

There is no recipe yet for timers and deadlines, error handling and retries, process versioning and migration,
or process tests against a remote engine. If you need one of these, the
[FAQ](faq.md#is-there-a-recipe-for-timers-error-handling-or-migration) says where to look meanwhile.

## How a recipe and its background fit together

- The **background page** has no code. It answers: what is the problem, why do engines behave this way, what
  did the recipe choose, and what are the alternatives and their costs?
- The **recipe README** shows the solution: versions, how it works, how to run and test it, what to copy and
  what bites you. Every README follows the same
  [template](../RECIPE_TEMPLATE.md).

Where a claim comes from is listed in the [sources](sources.md).
