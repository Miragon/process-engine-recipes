# Sending process events to other systems

**The question:** how do other systems learn that a process started, a task completed or a process ended, for
every process on the engine and without a listener in each model?

**Recipe:** [`cibseven-engine-plugin-history-events`](../../recipes/cibseven/engine-plugin-history-events/README.md),
built and tested on CIB seven 2.2 with Java 21. This page has no code; the recipe has all of it.

## The problem

A reporting system, a customer portal or another service wants to follow what happens in your processes. You
could add a listener or a send task to every model, but then every modeller has to remember it, and the
integration is spread over all models.

Two questions decide the design:

1. **Where do the events come from**, so that every process is covered without touching the models?
2. **When exactly is an event published**, relative to the database transaction of the process step? This one
   decides whether events can be lost, duplicated or wrong.

## Why engines behave this way

**The engine already produces the events.** A Camunda 7 compatible engine records what happens as *history
events* and hands them to a history event handler; the default handler writes them to the history tables that
Cockpit reads. Further handlers can be added `[S4]`. A *process engine plugin* is the hook to do that: it is
called while the engine starts and can change its configuration `[S5]`.

**The events are produced inside the engine transaction.** The engine works through a process step in one
transaction and commits when it reaches a wait state; if something fails on the way, the step rolls back
`[S2]`. A handler is called in the middle of that transaction, before anyone knows whether it will commit.

That timing leaves three options, and none of them is free:

In each picture, green is the commit and blue is the moment the event leaves the service.

**Publish inside the transaction**

![Publish inside the transaction: the step runs, publishes, then commits or rolls back](../images/publish-inside.svg)

**Publish after the commit**

![Publish after the commit: the step runs, commits, then publishes](../images/publish-after-commit.svg)

**Through an outbox table**

![Outbox: the step writes an outbox row, commits, and a relay publishes the row](../images/publish-outbox.svg)

| Publish … | Guarantee | The risk |
|---|---|---|
| inside the transaction | none that is useful | the step rolls back after the send: consumers saw an event for something that did not happen. A slow or failing broker also slows or fails the process step |
| after the commit | at most once | the commit succeeded, the send fails or the service stops in between: the event is lost and nothing notices |
| through an outbox table | at least once | the event row commits with the process step and a separate relay publishes it. Consumers must cope with duplicates, and you build and run the relay |

The terms wait state and transaction are explained in the blueprints'
[process engine foundations](https://github.com/Miragon/process-engine-blueprints/blob/main/docs/foundations/process-engine.md) and
[architecture decisions](https://github.com/Miragon/process-engine-blueprints/blob/main/docs/foundations/architecture-decisions.md).

## What the recipe chooses

- **Source:** a process engine plugin adds one history event handler. It covers every process on the engine,
  and the default handler stays, so Cockpit keeps its history.
- **Timing:** publish **after the commit**. A step that rolls back sends nothing.
- **Shape:** the handler turns engine events into a small process event of its own and passes it to a port; an
  adapter behind the port sends it to the broker. The broker can be exchanged without touching the plugin.

The recipe accepts the loss window of "after commit" and says so. That fits consumers that can tolerate a
missing event, such as a live dashboard. It does not fit consumers that must see every event, such as billing
or an audit trail: use an outbox there.

## Alternatives and what they cost

| Approach | You gain | You pay with | Choose it when |
|---|---|---|---|
| **Listeners or send tasks in each model** | events are visible in the model and can differ per process | every model has to carry them; easy to forget | only a few business events matter and they belong to the process logic |
| **Engine plugin with a history event handler** (this recipe) | every process is covered, no change to any model | it uses internal engine classes, so it must be retested on every engine upgrade | you need technical events across all processes |
| **Spring events from the engine's Spring Boot starter** `[S6]` | no plugin of your own | only inside a Spring Boot application with that starter, not on a shared engine | the engine is embedded in a Spring Boot service |
| **An outbox table** | no event is lost | a table, a relay and consumers that handle duplicates | consumers must see every event |
| **Consumers query the engine's history** | nothing to build on the engine side | consumers depend on the engine's API and data model, and they poll | few consumers, no need for near-real-time |

*This table is our assessment, not a measurement. The recipe implements and tests the second row only.*

## Limits and engine differences

- **At most once.** See above; the recipe names the outbox as the alternative but does not implement it.
- **Internal API.** The handler and the plugin use classes from the engine's implementation packages. They are
  not part of the public API and can change between versions.
- **The history level decides which events exist.** With history switched off, the handler receives nothing.
- **Order on the broker is a separate question.** Events of one instance can overtake each other unless they
  share a partition or key.
- **Camunda 8 works differently.** It has no history event handlers or engine plugins of this kind; records
  leave the cluster through exporters `[S3]`. This recipe does not transfer to Camunda 8.

## Where to go next

- The solution: [`cibseven-engine-plugin-history-events`](../../recipes/cibseven/engine-plugin-history-events/README.md)
- What happens when a step fails, and what a shared transaction does and does not cover: the blueprints'
  [FAQ](https://github.com/Miragon/process-engine-blueprints/blob/main/docs/faq.md)
