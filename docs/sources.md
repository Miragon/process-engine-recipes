# Sources

**Research date: 2026-11-30.** The linked pages were checked on that date. Engine behaviour can change between
versions: each recipe names the version it was built and tested for.

## How claims are marked

- A tag such as `[S2]` after a statement points to an entry below, a page of the engine's own documentation.
- Tables headed "Alternatives and what they cost" are **assessments by the authors**, and say so.
- Statements about what a recipe does are backed by its code and its automated test; the recipe README links
  to both.

The Camunda 7 manual is the common ancestor of the CIB seven documentation, which publishes its own version of
the same pages.

| Tag | Statement | Source |
|---|---|---|
| S1 | The engine can be tested in a JUnit test, with an engine created for the test | Testing: [Camunda 7](https://docs.camunda.org/manual/7.24/user-guide/testing/), [CIB seven](https://docs.cibseven.org/manual/latest/user-guide/testing/) |
| S2 | The engine continues an instance within one transaction until it reaches a wait state; a failure rolls back to the last wait state. An asynchronous continuation creates a job that the job executor runs later | Transactions in processes: [Camunda 7](https://docs.camunda.org/manual/7.24/user-guide/process-engine/transactions-in-processes/), [CIB seven](https://docs.cibseven.org/manual/latest/user-guide/process-engine/transactions-in-processes/) |
| S3 | Camunda 8's engine, Zeebe, is a cluster of gateways and brokers that clients connect to; records leave it through exporters | [Zeebe architecture](https://docs.camunda.io/docs/components/zeebe/technical-concepts/architecture/) |
| S4 | The engine delivers history events to a history event handler; the default handler writes to the history database, and custom handlers can be provided | Custom history implementation: [Camunda 7](https://docs.camunda.org/manual/7.24/user-guide/process-engine/history/custom-implementation/), [CIB seven](https://docs.cibseven.org/manual/latest/user-guide/process-engine/history/custom-implementation/) |
| S5 | A process engine plugin hooks into the start of the engine and can change its configuration | Process engine plugins: [Camunda 7](https://docs.camunda.org/manual/7.24/user-guide/process-engine/process-engine-plugins/), [CIB seven](https://docs.cibseven.org/manual/latest/user-guide/process-engine/process-engine-plugins/) |
| S6 | The Spring Boot starter can publish engine events, history events included, as Spring application events | [The Spring event bridge (Camunda 7)](https://docs.camunda.org/manual/7.24/user-guide/spring-boot-integration/the-spring-event-bridge/) |

## Not yet checked

- The outbox approach and the other alternatives are described from general practice; this repository has no
  code that proves them.
- No page has been read by test readers or reviewed by the engine vendors.
