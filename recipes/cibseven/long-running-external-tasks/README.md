# cibseven-long-running-external-tasks

The work behind an external task takes minutes, longer than the worker's lock, and the engine hands the task to the next worker while the first one is still busy. This recipe shows three ways to run such work, chosen by who does it: the worker holds the task with a heartbeat, the other system replies later, or your own service completes the task and replies itself.

**Serves:** Kotlin and Java developers whose external task workers call slow or asynchronous systems.

## Ingredients

| Component | Version |
| --- | --- |
| CIB seven | 3.0.0 |
| Spring Boot | 4.2.0 |
| Kotlin | 2.5.0 |
| Java | 21 |
| [bpmn-to-code](https://github.com/Miragon/bpmn-to-code) | 7.2.1 |
| Spring Modulith (tests only) | 2.2.0 |

You need a JDK 21. `./gradlew` downloads Gradle, and the engine runs on an in-memory H2 database. Versions are pinned in [`gradle/libs.versions.toml`](gradle/libs.versions.toml).

## How it works

**The lock is not a time limit for the work.** A worker fetches an external task with a lock duration, here the client's default of 20 seconds (`camunda.bpm.client.lock-duration`). The engine sets no upper bound. While the lock runs, no other worker fetches the task. Once it runs out, the next fetch gets the task again, although the first worker may still be working on it. [`ExternalTaskLockTest`](src/test/kotlin/io/miragon/miravelo/ExternalTaskLockTest.kt) shows this on the engine:

- After the lock runs out, a second worker fetches the same task and does the work again. The first worker can no longer complete it: the engine refuses with `locked by worker 'worker-b'`.
- Replicas that share a worker id both get the task, and the engine cannot tell them apart. The slower replica fails with `NotFoundException`, after it has done the work.
- A worker that calls `extendLock` before the lock runs out keeps the task.

**The client calls its handlers one after another.** The external task client fetches tasks of all topics in one request and calls the handler of each task in its single thread. A handler that blocks for minutes stops every other topic, and the locks of the tasks the client has already fetched run out meanwhile. Every handler in this recipe returns within milliseconds.

**Which route when.** Who does the slow work decides the route:

| | A: hold the task | B: the other system replies | C: your service replies |
| --- | --- | --- | --- |
| Who does the work | your worker, in a synchronous call | the other system, after it accepted the request | your service, in a synchronous call after the task is completed |
| Upper bound of the work | the HTTP read timeout | the deadline timer in the model | the deadline timer in the model |
| Where the timeout is set | `ident-service.read-timeout` | `credit-check.reply-timeout` | `payment.verification-timeout` |
| When this service crashes | the lock runs out, another worker does the work again | nothing is lost: the reply reaches any instance | the work is lost, the deadline ends the process |
| Threads in this service | one per running work, plus one thread that extends the locks | none while it waits | one per running work |
| What Cockpit shows meanwhile | a locked external task | a process waiting in a receive task | a process waiting in a receive task |

MiraVelo, a bike leasing company, is one Spring Boot application with one [Spring Modulith](https://spring.io/projects/spring-modulith) module per domain. All three modules take part in a leasing application: the applicant's identity, their credit and the account for the direct debit are checked. Each module shows one route with its own process, and no module uses another one, so each route can be copied on its own:

| Module | Process | Slow step | Route |
| --- | --- | --- | --- |
| `identity` | verifies the applicant's identity from a photo of the ID document and a selfie | the ident service checks synchronously, for minutes | A |
| `creditcheck` | checks the applicant's credit | the credit agency answers later through a webhook | B |
| `payment` | verifies the account for the direct debit | the bank API verifies synchronously, for minutes | C |
| `simulatedsystems` | none | stands in for the ident service, the credit agency and the bank, over HTTP only | |

Inside a module the hexagonal layering follows process-engine-blueprints: one use case per purpose in `application/port/inbound`, implemented by one service each in `application/service`; the worker and one REST controller per endpoint in `adapter/inbound`, each calling one use case; the outbound ports in `application/port/outbound`, implemented by the adapters for the other system and the engine REST API in `adapter/outbound`; the Process API generated from the model in `adapter/process`; value types in `domain`. The services and workers reach the engine only over `/engine-rest`, as they would a remote engine.

### Route A: hold the task with a heartbeat

![The identity verification process: the start event Identity documents uploaded, the external task Verify identity and the end event Identity checked](images/identity-verification.png)

1. [`VerifyIdentityWorker`](src/main/kotlin/io/miragon/miravelo/identity/adapter/inbound/cibseven/VerifyIdentityWorker.kt) hands the task to a fixed pool of `identity.worker-threads` threads and returns, so the client fetches other tasks at once.
2. At the hand-over, the worker starts an `ExtendedLock`, the heartbeat, which calls `extendLock` with the lock duration every half lock duration. A task that waits for a free thread keeps its lock too.
3. The thread runs [`VerifyIdentityService`](src/main/kotlin/io/miragon/miravelo/identity/application/service/VerifyIdentityService.kt), which calls the ident service through [`IdentServiceAdapter`](src/main/kotlin/io/miragon/miravelo/identity/adapter/outbound/identservice/IdentServiceAdapter.kt), with the external task id as `Idempotency-Key`. The ident service checks that the ID document is genuine and shows the person in the selfie. Its read timeout bounds the work.
4. When the verification is done, the heartbeat stops. On success the worker completes the task with `identityVerificationResult` (`VERIFIED` or `REJECTED`). On an error it reports a failure: three attempts, 10 seconds apart, then an incident.
5. When the engine refuses an `extendLock` because another worker holds the task, or the task is gone, the heartbeat marks the work as lost. The worker then neither completes nor fails the task and logs a warning.

### Route B: the other system replies

![The credit check process: the external task Request credit check, the receive task Receive credit check result with the timer Reply deadline passed, and the end events Credit check completed and Credit check timed out](images/credit-check.png)

1. [`RequestCreditCheckWorker`](src/main/kotlin/io/miragon/miravelo/creditcheck/adapter/inbound/cibseven/RequestCreditCheckWorker.kt) hands the request to the credit agency through [`RequestCreditCheckService`](src/main/kotlin/io/miragon/miravelo/creditcheck/application/service/RequestCreditCheckService.kt) and [`CreditAgencyAdapter`](src/main/kotlin/io/miragon/miravelo/creditcheck/adapter/outbound/creditagency/CreditAgencyAdapter.kt), with the external task id as `creditCheckRequestId` and this service's result URL. Only then does it complete the task. The lock covers this call only.
2. `Receive credit check result` waits for the message `creditCheck.resultReceived`. No external task and no lock exist while the process waits.
3. The agency posts its result to `POST /api/credit-check-results`. [`ReceiveCreditCheckResultService`](src/main/kotlin/io/miragon/miravelo/creditcheck/application/service/ReceiveCreditCheckResultService.kt) correlates it by `creditCheckRequestId`. Without a result by `creditCheckReplyDeadline`, the process ends at `Credit check timed out`.

The service keeps nothing in memory between request and result: the engine stores the request id in the waiting process, so the result may reach any instance, also after a restart. Every result gets an answer the agency can act on:

| Situation | How it is detected | Answer |
| --- | --- | --- |
| The process waits for this request | the correlation succeeds | `202 {"handling":"CORRELATED"}` |
| Too early: the agency answers before the worker has completed the task | no process waits, but the external task with this id still exists | `409 {"handling":"TOO_EARLY"}`: deliver again later |
| A duplicate, a result after the deadline, or an unknown id | neither a waiting process nor the external task | `202 {"handling":"IGNORED"}`: stop delivering |
| No result at all | the timer on the receive task | the process ends at `Credit check timed out` |

Detecting an early result relies on the model: `Request credit check` has no `asyncAfter`, so completing it reaches the receive task in the same transaction.

### Route C: your service replies

![The account verification process: the external task Request account verification, the receive task Receive account verification with the timer Verification deadline passed, and the end events Account verified and Manual verification needed](images/account-verification.png)

1. [`RequestAccountVerificationWorker`](src/main/kotlin/io/miragon/miravelo/payment/adapter/inbound/cibseven/RequestAccountVerificationWorker.kt) completes the task first, with the external task id as `accountVerificationRequestId`. The service task has ended now. Only then does the worker start the verification in a thread of its own, from a fixed pool of `payment.worker-threads` threads, and returns. The thread runs [`VerifyAccountService`](src/main/kotlin/io/miragon/miravelo/payment/application/service/VerifyAccountService.kt).
2. The process waits in `Receive account verification`, without an external task.
3. The service calls the bank through [`BankAdapter`](src/main/kotlin/io/miragon/miravelo/payment/adapter/outbound/bank/BankAdapter.kt), with the request id as `Idempotency-Key`, up to three times, 2 seconds apart. It correlates the result through [`AccountVerificationProcessAdapter`](src/main/kotlin/io/miragon/miravelo/payment/adapter/outbound/engine/AccountVerificationProcessAdapter.kt), and the process ends at `Account verified`.
4. When the bank does not answer or the correlation fails, the worker's thread only logs. The timer `Verification deadline passed` ends the process at `Manual verification needed`, at the start time plus `payment.verification-timeout`.

The order is the opposite of route B on purpose. In B, sending is the durable hand-over to another system, so it comes before `complete`. In C the running work lives only in memory either way, and after a crash only the deadline helps. Completing first rules out a result that arrives before the process waits for it.

## Cook it

```bash
./gradlew bootRun
```

Start one process per route:

```bash
curl -X POST -H 'Content-Type: application/json' -d '{"applicationId": "APP-1"}' http://localhost:8080/api/identity-verifications
curl -X POST -H 'Content-Type: application/json' -d '{"applicationId": "APP-1"}' http://localhost:8080/api/credit-checks
curl -X POST -H 'Content-Type: application/json' -d '{"iban": "DE02120300000000202051"}' http://localhost:8080/api/account-verifications
```

Only route A leaves an external task. Ask for it twice, a few seconds apart: the worker stays the same and `lockExpirationTime` moves ahead.

```bash
curl http://localhost:8080/engine-rest/external-task
```

Routes B and C wait in their receive tasks without a lock:

```bash
curl 'http://localhost:8080/engine-rest/execution?activityId=receiveTask_receiveCreditCheckResult'
curl 'http://localhost:8080/engine-rest/execution?activityId=receiveTask_receiveAccountVerification'
```

After 45 seconds the bank answers and the account verification ends at `Account verified`. After 60 seconds the credit agency delivers its result, and the credit check ends at `Credit check completed`. After 90 seconds the ident service has checked the documents, and the identity verification ends at `Identity checked` with `identityVerificationResult`. The history shows how long each step took:

```bash
curl 'http://localhost:8080/engine-rest/history/activity-instance?sortBy=startTime&sortOrder=asc'
```

To see a deadline, start the service with a timeout shorter than the bank. The account verification ends at `Manual verification needed` after 15 seconds, and the late bank result is logged as `no process waits for it`:

```bash
./gradlew bootRun --args='--payment.verification-timeout=PT15S'
```

## Taste test

`./gradlew build` starts the whole service once on port 18080, with the real workers polling the engine over REST. The tests lock for 2 seconds and the ident service and the bank take 6 seconds, three times the lock. Scripted doubles in front of the HTTP clients record each call and, where a test needs it, hold or fail it.

[`IdentityRouteTest`](src/test/kotlin/io/miragon/miravelo/identity/IdentityRouteTest.kt), route A:

- The verification takes three times as long as the lock. The lock is extended (its expiration time moves ahead under the same worker), the ident service is called exactly once, and the process ends with `identityVerificationResult`.
- While a verification runs, a credit check started next to it goes out within 3 seconds: the handler does not block the client.
- When another worker takes over the lock, the worker does not complete the task, and the task stays with the other worker.
- When the ident service cannot be reached, the task keeps two retries and the error message.

[`CreditCheckRouteTest`](src/test/kotlin/io/miragon/miravelo/creditcheck/CreditCheckRouteTest.kt), route B:

- The worker completes its task in less than the lock duration, no external task exists while the process waits, and a result that arrives five minutes later (the engine clock moved with `ClockUtil`) completes the process. The request was sent exactly once.
- A result delivered before the worker has completed its task gets `409 TOO_EARLY`; delivered again, it is correlated.
- A second result for the same request gets `202 IGNORED` and does not change the outcome.
- When the deadline timer fires, the process ends at `Credit check timed out`, and a late result is ignored.
- When the agency throws, the external task keeps two retries and the error message.
- A result for an unknown request is ignored.

[`PaymentRouteTest`](src/test/kotlin/io/miragon/miravelo/payment/PaymentRouteTest.kt), route C:

- The task is completed in less than the lock duration, no external task exists while the bank works, the bank is called once, and the process ends at `Account verified` with the result.
- Five verifications started at once all wait in the receive task within 2 seconds, while the bank holds every call.
- When the bank cannot be reached, the service tries three times, the process keeps waiting, and the deadline timer ends it at `Manual verification needed`.

[`ExternalTaskLockTest`](src/test/kotlin/io/miragon/miravelo/ExternalTaskLockTest.kt) shows the lock behaviour on the engine Java API, [`ModularityTest`](src/test/kotlin/io/miragon/miravelo/ModularityTest.kt) verifies with Spring Modulith that no module uses another one, and [`ArchitectureTest`](src/test/kotlin/io/miragon/miravelo/ArchitectureTest.kt) checks the hexagonal rules of process-engine-blueprints with ArchUnit.

The tests take element ids, topics and message names from the Process APIs that bpmn-to-code generates, so a renamed element breaks the build.

## Take it home

Copy the module of the route you need; each one has its own engine REST client and value types.

- **Route A:** copy `VerifyIdentityWorker`, and replace `IdentServiceAdapter` with the adapter of your system. Set its read timeout to the longest time the work may take. Your system should accept the same `Idempotency-Key` twice.
- **Route B:** model an external task followed by a receive task with a timer, without `asyncAfter` on the external task. Copy the worker, `ReceiveCreditCheckResultService` and `CreditCheckProcessAdapter`, and replace `CreditAgencyAdapter`. Your system has to send the request id back with its result, accept the same request id twice, and deliver a result again on HTTP 409 or 5xx. With a message broker instead of a webhook, put `ReceiveCreditCheckResultUseCase` behind the listener and send `TOO_EARLY` back to the queue.
- **Route C:** model it like route B. Copy the worker, `VerifyAccountService` and `AccountVerificationProcessAdapter`, and replace `BankAdapter`. Keep the order: complete, then start the thread.

| Setting | Default | Meaning |
| --- | --- | --- |
| `camunda.bpm.client.lock-duration` | `20000` | milliseconds a fetched task stays locked; route A extends it every half of it |
| `camunda.bpm.client.worker-id` | `miravelo-worker-${random.uuid}` | one id per running instance, so the engine can tell replicas apart |
| `camunda.bpm.client.base-url`, `engine-rest.base-url` | this service's `/engine-rest` | the engine REST API, of a remote engine too |
| `identity.worker-threads` | `4` | identities verified at the same time |
| `ident-service.url`, `ident-service.read-timeout` | the simulated service, `PT5M` | the ident service and the upper bound of one verification |
| `credit-check.reply-timeout` | `PT10M` | how long a credit check waits for its result |
| `credit-agency.url`, `credit-agency.result-url` | the simulated agency, this service's `/api/credit-check-results` | the credit agency and where it delivers its result |
| `payment.verification-timeout` | `PT10M` | how long an account verification waits before it needs a person |
| `payment.worker-threads` | `4` | accounts verified at the same time |
| `bank.url`, `bank.read-timeout` | the simulated bank, `PT5M` | the bank API and the upper bound of one attempt |
| `simulated.ident-service.verification-time` | `PT90S` | how long the simulated ident service verifies |
| `simulated.credit-agency.reply-delay` | `PT60S` | how long the simulated agency works on a request |
| `simulated.bank.verification-time` | `PT45S` | how long the simulated bank verifies |

## Kitchen notes

- **A blocking handler stops every topic.** The client calls handlers one after another in one thread. Hand slow work to a thread pool of your own and return, as routes A and C do.
- **Extend the lock every half lock duration.** One missed or slow `extendLock` then still leaves time for the next one. Start the heartbeat at the hand-over, not when a thread picks the task up, or tasks waiting in the pool lose their lock.
- **Do not complete after a lost lock.** Another worker owns the task and does the work again. The engine refuses a `complete` from the old worker anyway, but only because the worker ids differ.
- **The engine does not check the lock when a task is completed.** `complete` only checks the worker id. Give every instance its own worker id, or replicas complete each other's tasks.
- **Timeouts sit in more places than the client.** The read timeout of your HTTP client bounds route A's work; a proxy or load balancer between you and the slow system may cut the call earlier. Set them to match.
- **Every route repeats calls.** A task fetched again after a lost lock, a retry after a failure, or a request sent before a failed `complete` reaches the other system twice. The external task id stays the same, so pass it as idempotency key or request id.
- **An early result is refused, not buffered (route B).** The engine has no message buffer: a message for a process that does not wait yet fails. The service answers 409 and relies on the sender to deliver again.
- **The running work of route C lives in memory.** A crash or a redeploy loses it, and only the deadline ends the process. Pick a deadline you can wait for, or use route A when the work must survive a restart.
- **Two results at the same moment (route B).** The engine's optimistic locking lets only one of them correlate. The other fails with HTTP 500 and gets `IGNORED` when it is delivered again. No test covers this race.
- **The deadline is fixed when the process starts.** `creditCheckReplyDeadline` and `accountVerificationDeadline` are the start time plus the timeout; a changed setting affects only new processes.
- **The thread pools have unbounded queues.** The client keeps fetching while all threads are busy, and route A keeps the waiting tasks locked. Size the pool for your load; for back pressure, close the topic subscription while the pool is full and open it again afterwards.
- **The tests use a fixed port.** The external task client reads its base URL when the application context starts, before a random port is known. Free port 18080 if a test cannot start.
- **Demo only:** the in-memory H2 database, which loses every waiting process on restart, the simulated systems, which keep their state in memory and always succeed, and the unprotected engine REST API.

## Variations

- **A longer lock per topic:** `@ExternalTaskSubscription(lockDuration = …)`. Choose it when the work has a known upper bound and losing it on a crash for the length of the lock is acceptable; it needs no heartbeat.
- **Back to the task from the deadline in route C:** route the timer to the external task again instead of to `Manual verification needed`, so a lost verification is retried. Choose it when the work is idempotent and a person is not needed.
- **A message intermediate catch event after an event-based gateway** instead of the receive task with a boundary timer. Choose it when there are more than two outcomes to wait for.
- **Camunda 8:** a job worker has a timeout like the lock and can extend it with `UpdateJobTimeout`; Zeebe buffers a published message for its time to live, so an early reply needs no retry.
