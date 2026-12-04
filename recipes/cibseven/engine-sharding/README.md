# cibseven-engine-sharding

A CIB seven engine runs on one database. With many process instances, or with data that has to stay apart per region or client, you want to spread the process data across several schemas or databases, and the engine has no built-in sharding. This recipe runs one engine per shard in one Spring Boot application and routes every start, task and message to the engine that owns the process.

**Serves:** Java teams on CIB seven, Operaton or Camunda 7 who need to split process data by region or client, or who want the engine apart from their business data.

![Three curl calls start one leasing application per region; psql shows each instance only in the schema of its region: north, south and west](images/one-instance-per-shard.png)

## Ingredients

| Component | Version |
| --- | --- |
| CIB seven | 3.0.0 |
| Spring Boot | 4.1.3 |
| Java | 21 |
| PostgreSQL | 17.7 |
| Testcontainers | 2.0.5 (managed by Spring Boot) |
| [bpmn-to-code](https://github.com/Miragon/bpmn-to-code) | 7.0.1 |

You need a JDK 21 and Docker or Podman with Compose. **The build needs Docker:** the tests start PostgreSQL with Testcontainers. Versions are pinned in [`pom.xml`](pom.xml) and [`stack/docker-compose.yml`](stack/docker-compose.yml). The tests read the PostgreSQL image from the compose file, so both always use the same one.

## How it works

### Sharding in one picture

Sharding splits data horizontally: every shard holds the complete tables, but only for a part of the records. A **shard key** (here the customer's region) decides which part, and a **router** sends each call to the shard that owns the record. Applied to a process engine, every shard is a complete engine with its own tables, jobs and history:

```mermaid
flowchart LR
    request(["Start · task · message<br/>for application APP-42"])
    router{"Router<br/>region → shard"}
    business[("Business data<br/>APP-42 · region SOUTH")]
    subgraph north["Shard north"]
        en["Engine"] --- dn[("Engine tables")]
    end
    subgraph south["Shard south"]
        es["Engine"] --- ds[("Engine tables")]
    end
    subgraph west["Shard west"]
        ew["Engine"] --- dw[("Engine tables")]
    end

    request --> router
    router -. "looks up the region" .-> business
    router -- NORTH --> en
    router == SOUTH ==> es
    router -- WEST --> ew
```

Three decisions shape every sharding setup:

| Decision | Options | This recipe |
| --- | --- | --- |
| Shard key | region, client, hash of an id | the customer's region: stable, and it matches "data stays per region" |
| Where the key → shard mapping lives | lookup table, configuration map, hash function | a configuration map, region → shard |
| How a later call finds the shard | stored with the business data, encoded in the business key, ask every shard | the region stored with the application |

The engine can separate data at four levels. Only the first two come out of the box:

| Level | What is separate | Engines | Starter support |
| --- | --- | --- | --- |
| Tenant id | rows in the same tables | one | yes |
| Own database for the engine | engine tables apart from business data | one | yes (`camundaBpmDataSource`), profile `engine-db` |
| Schema per shard | tables in one database | one per shard | no, wired here, profile `shard-schemas` |
| Database per shard | whole databases | one per shard | no, wired here, profile `shard-databases` |

The price is the same at every level above the first: no transaction and no query spans two shards, and every engine costs memory. [Kitchen notes](#kitchen-notes) lists the details, [Variations](#variations) the alternatives.

### This recipe in detail

The scenario is the MiraVelo bike leasing. A customer submits a leasing application in a region (`NORTH`, `SOUTH`, `WEST`). The process [`bike-leasing.bpmn`](src/main/resources/bpmn/bike-leasing.bpmn) checks the credit in an async service task, waits for the approval user task and then for the message `bikeDelivered`. That covers the three ways a call has to reach the right engine: a job, a task and a message. Save points on the start event and after the approval add two more jobs, so every step after a call runs on the job executor of the owning shard.

**The region is the shard key.** The application stores its region with the business data in a central database. Every later call loads the application, reads the region and maps it to a shard. No shard id is stored, and the business key stays the plain application id.

```mermaid
flowchart LR
    client(["REST client"])
    subgraph app["One Spring Boot application"]
        subgraph inbound["Inbound adapters"]
            rest["LeasingApplicationController"]
            delegate["CheckCreditDelegate"]
        end
        subgraph core["Application"]
            usecases["Submit · Approve · ConfirmDelivery<br/>use cases"]
            ports["LeasingApplicationRepository<br/>LeasingProcess (outbound ports)"]
        end
        subgraph outbound["Outbound adapters"]
            repo["JdbcLeasingApplicationRepository"]
            adapter["ShardedLeasingProcessAdapter"]
            router{{"ShardRouter<br/>region → shard → engine"}}
        end
        subgraph engines["Process engines"]
            north["north<br/>(starter engine)"]
            south["south<br/>(ShardEngines)"]
            west["west<br/>(ShardEngines)"]
        end
    end
    business[("miravelo<br/>leasing_application")]
    shardNorth[("north")]
    shardSouth[("south")]
    shardWest[("west")]

    client --> rest --> usecases --> ports
    ports --> repo --> business
    ports --> adapter --> router
    router --> north --> shardNorth
    router --> south --> shardSouth
    router --> west --> shardWest
    north & south & west -. async job .-> delegate --> usecases
```

The application layer knows the `Region`, because it is a business attribute. Shards, engines and data sources exist only in the outbound adapter [`adapter/outbound/cibseven`](src/main/java/io/miragon/miravelo/leasing/adapter/outbound/cibseven):

| Class | Role |
| --- | --- |
| [`ShardingProperties`](src/main/java/io/miragon/miravelo/leasing/adapter/outbound/cibseven/sharding/ShardingProperties.java) | `miravelo.sharding.regions` (region → shard) and `miravelo.sharding.shards` (JDBC URL, credentials and optional schema per shard) |
| [`DataSourceConfiguration`](src/main/java/io/miragon/miravelo/leasing/adapter/outbound/cibseven/sharding/DataSourceConfiguration.java) | The business data source and transaction manager as `@Primary`, and `camundaBpmDataSource` / `camundaBpmTransactionManager` for the shard the starter engine serves |
| [`ShardEngines`](src/main/java/io/miragon/miravelo/leasing/adapter/outbound/cibseven/sharding/ShardEngines.java) | Builds one engine for every other shard, each with its own connection pool, transaction manager and job executor, and closes them in order |
| [`ShardRouter`](src/main/java/io/miragon/miravelo/leasing/adapter/outbound/cibseven/sharding/ShardRouter.java) | Maps each region to its engine and refuses to start if a region has no shard |
| [`ShardedLeasingProcessAdapter`](src/main/java/io/miragon/miravelo/leasing/adapter/outbound/cibseven/ShardedLeasingProcessAdapter.java) | Starts, completes tasks and correlates messages on the engine the router returns |

The CIB seven starter builds exactly one engine. This recipe keeps it and lets it serve the shard named in `camunda.bpm.process-engine-name`. `ShardEngines` builds the others the way the starter would: it reuses every `ProcessEnginePlugin` bean of the starter (history level, id generator, admin user, filter, auto-deployment, job retries) and then sets what differs per shard:

```java
configuration.getProcessEnginePlugins().add(new CompositeProcessEnginePlugin(starterPlugins));
configuration.getProcessEnginePlugins().add(new AbstractProcessEnginePlugin() {
    @Override
    public void preInit(ProcessEngineConfigurationImpl shardConfiguration) {
        shardConfiguration.setProcessEngineName(shardName);
        shardConfiguration.setDataSource(dataSource);
        ((SpringProcessEngineConfiguration) shardConfiguration)
                .setTransactionManager(new JdbcTransactionManager(dataSource));
        shardConfiguration.setDatabaseSchema(shard.schema());
        shardConfiguration.setDatabaseTablePrefix(shard.tablePrefix());
        shardConfiguration.setJobExecutor(jobExecutor);
        shardConfiguration.setJobExecutorActivate(false);
    }
});
```

Each shard engine registers itself in `ProcessEngines`, so the REST API serves it at `/engine-rest/engine/<shard>/...`. The router does not use that static registry; it keeps its own map.

Approving an application shows the routing of a later call:

```mermaid
sequenceDiagram
    participant Client
    participant Service as ApproveApplicationService
    participant Repo as Business database
    participant Adapter as ShardedLeasingProcessAdapter
    participant Router as ShardRouter
    participant South as Engine "south"

    Client->>Service: approve(APP-42)
    Service->>Repo: findById(APP-42)
    Repo-->>Service: region SOUTH
    Service->>Adapter: approveApplication(APP-42, SOUTH)
    Adapter->>Router: engineFor(SOUTH)
    Router-->>Adapter: engine "south"
    Adapter->>South: complete task "Approve application" of business key APP-42
```

### Profiles

Three profiles share the code and differ only in YAML. All of them keep the business data in the database `miravelo`. [`stack/postgres/init.sql`](stack/postgres/init.sql) creates every database and schema.

| Profile | Engines | Where the process data lives |
| --- | --- | --- |
| `engine-db` | one, `default` | database `engine`, apart from the business data |
| `shard-schemas` (default) | `north`, `south`, `west` | database `engines`, one schema per shard |
| `shard-databases` | `north`, `south`, `west` | databases `engine_north`, `engine_south`, `engine_west` |

## Cook it

```bash
docker compose -f stack/docker-compose.yml up -d --wait
./mvnw spring-boot:run                                   # profile shard-schemas
```

Use `./mvnw spring-boot:run -Dspring-boot.run.profiles=shard-databases` (or `engine-db`) for the other profiles. Then submit one application per region:

```bash
for region in NORTH SOUTH WEST; do
  curl -s -H 'Content-Type: application/json' \
    -d "{\"customerName\":\"Ada\",\"region\":\"$region\"}" localhost:8080/applications; echo
done
```

Each call returns the application id. Look at the shards: `curl localhost:8080/engine-rest/engine` lists the three engines, and `curl "localhost:8080/engine-rest/engine/south/task?processInstanceBusinessKey=<id>"` shows the approval task of the southern application on `south` only. With `engine-db` there is one engine, `default`, and the plain `/engine-rest/task` works. Finish an application with:

```bash
curl -X POST localhost:8080/applications/<id>/approval
curl -X POST localhost:8080/applications/<id>/delivery
```

The approval task exists once the async credit check has run, about a second after the submit, and the delivery is open shortly after the approval, once its save-point job has run. Until then, and for a step that is already done, the API answers `409`; an unknown id gets `404`.

To see the rows, open `docker compose -f stack/docker-compose.yml exec postgres psql -U miravelo -d <database>` and query `act_hi_procinst`:

| Profile | Database | Table |
| --- | --- | --- |
| `shard-schemas` | `engines` | `north.act_hi_procinst`, `south.act_hi_procinst`, `west.act_hi_procinst` |
| `shard-databases` | `engine_north`, `engine_south`, `engine_west` | `act_hi_procinst` |
| `engine-db` | `engine` | `act_hi_procinst` |

All profiles share the business database `miravelo`. After switching profiles, applications from the previous one can no longer be approved, because their processes live in the other profile's engine tables. Start from a clean stack with `docker compose -f stack/docker-compose.yml down -v`, which also stops it.

## Taste test

`./mvnw -B verify` starts one PostgreSQL container with `stack/postgres/init.sql` and runs [`ShardedLeasingScenario`](src/test/java/io/miragon/miravelo/leasing/adapter/outbound/cibseven/sharding/ShardedLeasingScenario.java) once per profile: [`ShardSchemasTest`](src/test/java/io/miragon/miravelo/leasing/adapter/outbound/cibseven/sharding/ShardSchemasTest.java), [`ShardDatabasesTest`](src/test/java/io/miragon/miravelo/leasing/adapter/outbound/cibseven/sharding/ShardDatabasesTest.java) and [`EngineDatabaseTest`](src/test/java/io/miragon/miravelo/leasing/adapter/outbound/cibseven/sharding/EngineDatabaseTest.java). The tests check the tables with plain SQL, schema-qualified, and do not trust the engine's view:

- **One process per shard, end to end.** One application per region goes through submit, the async credit check, approval and the delivery message through the use cases. Afterwards its instance is finished in the owning shard and absent from every other shard.
- **Jobs run on every shard.** Each shard's `act_hi_job_log` has three successful jobs for its application (start event, credit check, after the approval), and `act_ru_job` is empty. Every engine has its own active job executor, so no shard silently falls back to the starter's. The test never runs a job by hand.
- **Every shard has its own deployment.** `act_re_procdef` of each shard contains `bikeLeasingProcess`.
- **Nothing leaks.** The database `miravelo` has no engine tables, and the `public` schema of `engines` has none either. With `engine-db`, the engine database has no business table.
- **The wrong shard does not know the instance.** While a southern application waits for `bikeDelivered`, correlating the message on `north` fails with `MismatchingMessageCorrelationException`; the same message on `south` completes it.

Unit tests without an engine cover the router, the adapter, the delegate and the use case services. With the image already pulled, the build takes about 15 seconds.

[`./e2e.sh`](e2e.sh) checks what the build does not: it packages the jar, starts [`stack/docker-compose.yml`](stack/docker-compose.yml) and runs the jar once per profile with its real configuration. For every region it drives one application through the REST API and checks with `psql` that the instance is finished in its shard and absent from the others. It also expects `409` for a repeated delivery, `404` for an unknown application and `400` for a missing region, and it fails if the build changed the committed Process API. CI runs both the build and `./e2e.sh` on every change to the recipe, so a Dependabot update only merges when all three profiles still work.

## Take it home

Copy the package `adapter/outbound/cibseven/sharding` and the adapter that calls it. Then:

1. Replace `Region` with your shard key, and keep the key in your business data so that every later call can find the shard.
2. List your shards and the key → shard map under `miravelo.sharding`, and name the starter's shard in `camunda.bpm.process-engine-name`.
3. Inject `ShardRouter` wherever you would inject `RuntimeService` or `TaskService`, and ask it for the engine first.

Configuration of the profile `shard-schemas`:

```yaml
camunda:
  bpm:
    process-engine-name: north          # the shard the starter engine serves
    database:
      schema-name: north                # the starter engine reads its schema from here
      table-prefix: north.

miravelo:
  sharding:
    regions:                            # shard key → shard
      north: north
      south: south
      west: west
    shards:                             # every shard, the starter's included; its schema comes from camunda.bpm.database
      north:
        url: jdbc:postgresql://localhost:5432/engines?currentSchema=north
        username: miravelo
        password: miravelo
      south:
        url: jdbc:postgresql://localhost:5432/engines?currentSchema=south
        username: miravelo
        password: miravelo
        schema: south
      # west: the same
```

For one database per shard, leave out `schema`, `schema-name` and `table-prefix` and point each `url` to its database (see [`application-shard-databases.yaml`](src/main/resources/application-shard-databases.yaml)). On Operaton and Fluxnova, the starter properties are `operaton.bpm.*` and `fluxnova.bpm.*`.

## Kitchen notes

- **A schema needs the table prefix and `currentSchema`.** `table-prefix: <schema>.` puts the schema into the SQL the engine runs, but not into the scripts that create the tables; those land in the connection's `search_path`, so add `currentSchema=<schema>` to the JDBC URL. `schema-name` alone fails at startup, because the engine requires the prefix to be `<schema>.`. With `currentSchema` but neither setting, the engine looks for existing tables in every schema, finds another shard's tables and skips creating its own. Use lowercase schema names.
- **Only the starter engine reads `camunda.bpm.*` directly.** The other shards get the same settings because `ShardEngines` reuses the starter's plugin beans. Do not define a second `ProcessEngineConfigurationImpl` bean: the starter backs off and its own beans fail on the ambiguity.
- **The business data source must be `@Primary`, with its own transaction manager.** As soon as `camundaBpmDataSource` exists, Spring Boot creates neither a data source nor a transaction manager. Without a `@Primary` business transaction manager, `@Transactional` business code silently runs against an engine database.
- **No transaction spans the business database and a shard.** The application is saved first and the process starts afterwards. If the start fails, the application exists without a process. Retry the start or clean up; in production, use an outbox or a reconciliation job.
- **No query spans the shards.** "All open approvals" means asking every engine and merging the results. Cockpit, reports and history cleanup work per shard.
- **Each shard runs its own job executor.** One shared executor would serve all engines in one acquisition loop, so a slow or unreachable shard delays the jobs of the others. Each executor takes the settings of `camunda.bpm.job-execution`, starts on `ApplicationReadyEvent` unless `enabled` is `false`, and stops before its engine and pool close. Thread pools add up: the settings apply per shard.
- **Each engine costs memory.** Every engine builds its own MyBatis session factory from the full mappings, about 40 MB of heap per engine in this setup. `useSharedSqlSessionFactory` would save that, but only works when all engines share one data source.
- **The mapping from region to shard is fixed for running instances.** The shard is derived, not stored. If you move a region to another shard, its running instances stay behind and can no longer be reached. Resharding and moving running instances are out of scope.
- **The REST API needs the engine name.** Without one, it looks for an engine named `default`, and `/engine-rest/task` answers `400 No process engine available` in the shard profiles. Use `/engine-rest/engine/<shard>/...`. External task workers need one subscription per shard, each against its shard's URL.
- **Cockpit sees one engine at a time.** Operate the shards with one web client that lists every shard's engine REST endpoint, as in [`cibseven-multi-engine-cockpit`](../multi-engine-cockpit/README.md). This recipe ships no web application.
- **Monitoring only covers the starter shard.** The health indicator and pool metrics of Spring Boot only see beans. The shard pools are not beans; add your own health check per shard.
- **Demo only.** The database password is committed and the REST API has no authentication.

## Variations

- **Tenant ids on one engine.** Set a tenant id on deployments and instances (`TenantIdProvider`). All tenants share the same tables. That separates rows for authorization, not data or load. Choose it when one database still copes and isolation is a matter of access rights.
- **Only the engine apart from the business data.** The profile `engine-db` on its own: `camundaBpmDataSource` with a separate database. No router needed.
- **Hash instead of a map.** Map a hash of the key to a shard when you need an even spread and have no residency rules. Adding a shard then moves most keys.
- **One service per shard.** Deploy the application once per region with one engine each, and route in front of it (gateway, message broker). Each instance stays a plain starter setup, at the cost of more deployments.
- **Camunda 8.** Zeebe partitions by itself: new instances go round-robin to partitions, and messages go to the partition of the hashed correlation key. If you need horizontal scale beyond a few shards, that is the better answer than doing it yourself.
