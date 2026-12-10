# camunda8-agentic-orchestration

You want an AI agent to decide what happens next in a case, but the process must keep control, the audit trail and the hand-off to people. This recipe shows two ways to do that on Camunda 8: your own job worker that asks an LLM, and the AI Agent connector.

**Serves:** Java developers who run processes on Camunda 8 and want an LLM in them.

![Operate shows the damage report process: the agent, an ad hoc sub-process with the AI Agent icon, looked up the contract and now waits on the user task Assess damage](images/agent-waits-for-service-team.png)

## Ingredients

| Component | Version |
| --- | --- |
| Camunda 8 | 8.10.13 |
| Spring Boot | 4.2.0 |
| Java | 21 |
| [`connector-agentic-ai`](https://docs.camunda.io/docs/components/connectors/out-of-the-box-connectors/agentic-ai-aiagent-subprocess/) | 8.10.11 |
| [LangChain4j](https://docs.langchain4j.dev) | 1.24.1 |
| [bpmn-to-code](https://github.com/Miragon/bpmn-to-code) | 7.1.0 |

You need Docker or Podman with Compose and [Ollama](https://ollama.com) with a model that calls tools, by default `qwen3.8:27b` (17 GB). Versions are pinned in [`pom.xml`](pom.xml) and [`stack/docker-compose.yml`](stack/docker-compose.yml).

## How it works

A customer reports damage to a leased bike. Depending on the leasing contract, the case ends with a repair, a replacement bike or the service team. Both processes share the activities `Look up contract`, `Book repair`, `Order replacement bike` and `Assess damage`, and one Spring Boot application runs their job workers and the connector.

| | Own job worker | AI Agent connector |
| --- | --- | --- |
| Model | [`damage-report-worker.bpmn`](src/main/resources/bpmn/damage-report-worker.bpmn) | [`damage-report-agent.bpmn`](src/main/resources/bpmn/damage-report-agent.bpmn) |
| The LLM decides | one value, `nextStep`: `REPAIR`, `REPLACEMENT_BIKE` or `SERVICE_TEAM` | which activity to start next, and when it is done |
| Who routes | the gateway `Next step?` | the agent; the activities of its ad hoc sub-process are its tools |
| Hand-off to a person | the gateway's default flow | the tool `Assess damage`, and `Review agent result` when the agent fails |
| Audit trail | `nextStep` and `triageReason` | `agentContext` and `agent.responseJson` |

**Own job worker.** [`TriageDamageWorker`](src/main/java/io/miragon/miravelo/damage/adapter/inbound/camunda/TriageDamageWorker.java) asks the port [`DamageTriage`](src/main/java/io/miragon/miravelo/damage/application/port/outbound/DamageTriage.java), whose adapter [`LlmDamageTriage`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/llm/LlmDamageTriage.java) asks Ollama for a JSON answer. An answer without a valid next step becomes `SERVICE_TEAM`.

**AI Agent connector.** `Handle damage report` is an ad hoc sub-process with the [AI Agent Sub-process](https://docs.camunda.io/docs/components/connectors/out-of-the-box-connectors/agentic-ai-aiagent-subprocess/) template. The agent answers `{"handled": ..., "summary": ...}`, and the gateway after it trusts `handled` only with an order id a tool wrote. Otherwise, and after 10 model calls, the case goes to `Review agent result`.

## Cook it

From this folder, start Ollama with the model, Camunda and the application:

```bash
ollama pull qwen3.8:27b
docker compose -f stack/docker-compose.yml up -d --wait
./mvnw spring-boot:run
```

To let Claude decide in your own worker (the connector stays on Ollama):

```bash
ANTHROPIC_API_KEY=<your key> ./mvnw spring-boot:run -Dspring-boot.run.profiles=anthropic
```

Report damage to each process:

```bash
for process in damageReportWorker damageReportAgent; do
  curl -X POST -H 'Content-Type: application/json' \
    -d "{\"processDefinitionId\": \"$process\", \"variables\": {\"contractId\": \"C-4711\", \"damageReport\": \"The rear brake is broken.\"}}" \
    http://localhost:8080/v2/process-instances
done
```

Open Operate at <http://localhost:8080/operate> and log in with `demo` / `demo`. Both instances end with a booked repair.

Now report a case the agent cannot decide alone. It waits on `Assess damage`, as in the screenshot:

```bash
curl -X POST -H 'Content-Type: application/json' \
  -d '{"processDefinitionId": "damageReportAgent", "variables": {"contractId": "C-4711", "damageReport": "I crashed into a pole. The frame looks bent, I am not sure whether it can be fixed."}}' \
  http://localhost:8080/v2/process-instances
```

Answer for the service team with the `userTaskKey` that the search returns, and the agent orders a replacement bike:

```bash
curl -X POST -H 'Content-Type: application/json' -d '{"filter": {"state": "CREATED"}}' \
  http://localhost:8080/v2/user-tasks/search
curl -X POST -H 'Content-Type: application/json' \
  -d '{"variables": {"assessment": "The frame is cracked. Order a replacement bike."}}' \
  http://localhost:8080/v2/user-tasks/<userTaskKey>/completion
```

Stop the stack with `docker compose -f stack/docker-compose.yml down -v`.

## Taste test

`./mvnw -B verify` needs Docker or Podman but no LLM: Camunda Process Test starts Camunda in a container, and WireMock plays the model APIs.

- [`DamageReportWorkerProcessTest`](src/test/java/io/miragon/miravelo/damage/adapter/process/DamageReportWorkerProcessTest.java) covers all three next steps. It takes element ids from the [Process API](src/main/java/io/miragon/miravelo/damage/adapter/process) that bpmn-to-code generates from the worker model, and the job workers take their job types from it, so a renamed element or job type breaks the build.
- [`DamageReportAgentProcessTest`](src/test/java/io/miragon/miravelo/damage/adapter/process/DamageReportAgentProcessTest.java) scripts the model with [`FakeLlm`](src/test/java/io/miragon/miravelo/damage/adapter/process/FakeLlm.java): a booked repair, a wait for the service team, and four failures that go to `Review agent result`.
- [`OllamaDamageTriageTest`](src/test/java/io/miragon/miravelo/damage/adapter/outbound/llm/OllamaDamageTriageTest.java) and [`AnthropicDamageTriageTest`](src/test/java/io/miragon/miravelo/damage/adapter/outbound/llm/AnthropicDamageTriageTest.java) check each adapter's request and how it reads the answer.

## Take it home

- **Own job worker:** copy the port `DamageTriage`, `adapter/outbound/llm` and `TriageDamageWorker` with their LangChain4j dependencies, and give the gateway a default flow to a person.
- **AI Agent connector:** add `spring-boot-starter-camunda-connectors` and `connector-agentic-ai`, and apply the template `AI Agent Sub-process` to an ad hoc sub-process.
- **Tests:** copy `FakeLlm`, the meta-annotation [`ProcessTest`](src/test/java/io/miragon/miravelo/damage/adapter/process/ProcessTest.java) and the adapter tests.

| Setting | Default | Meaning |
| --- | --- | --- |
| `spring.profiles.active` | unset | Ollama; `anthropic` switches your own worker to Claude |
| `llm.ollama.base-url`, `.model`, `.api-key` | `OLLAMA_*`, else `http://localhost:11434/v1`, `qwen3.8:27b`, `ollama` | an OpenAI-compatible server for the connector, and for your own worker without a profile |
| `llm.ollama.timeout` | `OLLAMA_TIMEOUT`, else `3m` | how long your own worker waits for one answer; raise it for a large model on a CPU |
| `llm.anthropic.*` | `ANTHROPIC_*`, model `claude-haiku-5-5` | the profile `anthropic` |
| `camunda.client.*` | `localhost:8080` and `26500` | the Camunda cluster |

## Kitchen notes

- **Trust the process data, not the summary.** `handled` is model text; map the order ids out of each tool so the gateway can check them.
- **The JSON response format can stop tool calls.** With a JSON schema, `qwen3.8:27b` called no tool and claimed a booked repair; use the text format with `Parse text as JSON`.
- **Catch the limit.** `MAXIMUM_NUMBER_OF_MODEL_CALLS_REACHED` fails the job unless an error expression turns it into a BPMN error for a boundary event.
- **Connector secrets need the prefix `SECRET_`.** `{{secrets.LLM_*}}` reads `SECRET_LLM_*`, which [`application.yaml`](src/main/resources/application.yaml) sets from `llm.ollama`.
- **Customer text is data.** Both prompts put the report into a `<report>` block and remove its angle brackets, so it cannot close the block; that limits prompt injection but does not stop it.
- **bpmn-to-code cannot read an ad hoc sub-process.** Its BPMN parser has no type for `adHocSubProcess`, so the Process API covers only the worker model; `DamageReportAgentProcessTest` names the agent model's elements by string.
- **Without Ollama, no decision.** The jobs fail and end in an incident.
- **Demo only:** H2 in memory, an unprotected API, the `demo` user and services that only log.

## Variations

This recipe uses the AI Agent Sub-process: the ad hoc sub-process is the agent, and the activities inside are its tools. The [AI Agent Task](https://docs.camunda.io/docs/components/connectors/out-of-the-box-connectors/agentic-ai-aiagent-task/) is the alternative: the agent is a service task, its tools sit in a separate ad hoc sub-process, and the loop between them is drawn in the model; choose it to see each round trip. The same case on CIB seven is [`cibseven-agentic-orchestration`](../../cibseven/agentic-orchestration/README.md).
