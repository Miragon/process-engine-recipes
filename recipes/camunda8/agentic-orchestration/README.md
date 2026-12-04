# camunda8-agentic-orchestration

An AI agent can decide what happens next in a case, but the process still needs control, an audit trail and a way to hand the case to a person. This recipe lets an AI agent choose the next step of a BPMN process while the engine keeps process control, the audit trail and the hand-off to people, once with an own job worker and once with the AI Agent connector.

**Serves:** Java developers who want to put an LLM into a Camunda 8 process without giving up control of it.

![Operate shows the damage report process: the agent looked up the contract and now waits on the user task Assess damage inside its ad hoc sub-process](images/agent-waits-for-service-team.png)

## Ingredients

| Component | Version |
| --- | --- |
| Camunda 8 | 8.10.13 |
| Spring Boot | 4.2.0 |
| Java | 21 |
| [`connector-agentic-ai`](https://docs.camunda.io/docs/components/connectors/out-of-the-box-connectors/agentic-ai-aiagent-subprocess/) | 8.10.11 |
| [LangChain4j](https://docs.langchain4j.dev) | 1.24.1 |

You need a JDK 21, Docker or Podman with Compose, and [Ollama](https://ollama.com) with a model that can call tools, by default `qwen3.8:27b`. Ollama answers for both routes; Claude is the alternative for the own worker. `./mvnw` downloads Maven. The process tests start Camunda in a container through [Camunda Process Test](https://docs.camunda.io/docs/apis-tools/testing/getting-started/) and need no LLM: WireMock 3.13.2 plays the APIs. Versions are pinned in [`pom.xml`](pom.xml) and [`stack/docker-compose.yml`](stack/docker-compose.yml).

## How it works

A customer reports damage to a leased bike. The process looks at the leasing contract and either books a repair, orders a replacement bike, or asks the service team. The same four activities exist in two processes, one per way to plug in the agent. One Spring Boot application runs the job workers and, embedded, the connector runtime with the AI Agent connector.

| | Own job worker | AI Agent connector |
| --- | --- | --- |
| Model | [`damage-report-worker.bpmn`](src/main/resources/bpmn/damage-report-worker.bpmn) | [`damage-report-agent.bpmn`](src/main/resources/bpmn/damage-report-agent.bpmn) |
| Who calls the LLM | [`TriageDamageWorker`](src/main/java/io/miragon/miravelo/damage/adapter/inbound/camunda/TriageDamageWorker.java) through the port [`DamageTriage`](src/main/java/io/miragon/miravelo/damage/application/port/outbound/DamageTriage.java) and the adapter of the active Spring profile | the AI Agent Sub-process (`io.camunda.agenticai:aiagent:subprocess:2`) on an ad hoc sub-process |
| What the agent decides | one value, `remedy`, from a fixed list (JSON schema) | which activity of the sub-process to start, again after every result, and when the work is done |
| Who routes | the exclusive gateway `Remedy?` | the agent; the activities inside are its tools |
| Hand-off to a person | the gateway's default flow to `Assess damage` | the tool `userTask_assessDamage` (a user task), and `Review agent result` when the agent does not handle the case or reaches its limit |
| Audit trail | `remedy` and `triageReason` in Operate | `agentContext` with the conversation, and `agent.responseJson` |

**Own job worker.** `Look up contract` writes `coverage`. `Triage damage` asks the port `DamageTriage` for a `TriageDecision`: one of `REPAIR`, `REPLACEMENT_BIKE` or `SERVICE_TEAM`, and a reason. The gateway routes on it. An answer of the model that names no valid remedy becomes `SERVICE_TEAM` in the adapter, and the gateway's default flow goes to the service team as well, so a doubtful case lands with a person. A failing call to the model fails the job: Camunda retries it and shows an incident. The agent decides once; the process model decides everything else.

**AI Agent connector.** The sub-process `Handle damage report` is an ad hoc sub-process with the [AI Agent Sub-process](https://docs.camunda.io/docs/components/connectors/out-of-the-box-connectors/agentic-ai-aiagent-subprocess/) of Camunda 8.10 (template `io.camunda.connectors.agenticai.ai-agent-subprocess.v2`). Each activity inside is a tool: its id is the tool's name, its documentation the description, `fromAi(toolCall.<name>, "<description>")` in an input mapping a parameter, and the output `toolCallResult` what it returns. The engine starts the activities the agent asks for and gives the agent their results. A user task makes the agent wait until a person completes it. The agent answers with a JSON object `{"handled": ..., "summary": ...}`. The gateway after the sub-process does not take the agent's word for it: it accepts `handled` true only when `repairOrderId` or `replacementOrderId` is set, which only the tools write. Anything else, also an answer that is no JSON or a `handled` that is no boolean, goes to `Review agent result`. After 10 model calls the connector raises `MAXIMUM_NUMBER_OF_MODEL_CALLS_REACHED`; the error expression turns it into the BPMN error `AGENT_LIMIT_REACHED`, and a boundary event sends the case to the same person.

**Ollama, Claude and the fake.** The own worker knows the LLM only through the port `DamageTriage`, so the Spring profile picks its adapter:

| Profile | Adapter of `DamageTriage` | Calls |
| --- | --- | --- |
| none: operation | [`LlmDamageTriage`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/llm/LlmDamageTriage.java) with LangChain4j's `OpenAiChatModel` | Ollama (`llm.ollama`), through the OpenAI-compatible API it serves under `/v1` |
| `anthropic`: the alternative | [`LlmDamageTriage`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/llm/LlmDamageTriage.java) with LangChain4j's `AnthropicChatModel` | Claude through the Anthropic API (`llm.anthropic`) |
| `fake`: tests only | [`FakeDamageTriage`](src/test/java/io/miragon/miravelo/damage/adapter/outbound/fake/FakeDamageTriage.java), in `src/test` | nothing: it decides by keywords in the report, the same way on every run |

`OpenAi` in `OpenAiChatModel` names the protocol, not the provider: Ollama, vLLM, OpenRouter and OpenAI itself all serve it, and no request goes to OpenAI unless `llm.ollama.base-url` points there. [`LlmDamageTriageConfiguration`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/llm/LlmDamageTriageConfiguration.java) builds the chat model per profile. Both ask for the answer as JSON schema, share the prompt in [`DamageTriageAssistant`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/llm/DamageTriageAssistant.java) and read it into [`ModelDecision`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/llm/ModelDecision.java), apart from the domain.

The connector has no port: it is the adapter, and Camunda ships it. The model configures it for Ollama: `provider.type` `openai` with the backend `custom` is the template's name for an OpenAI-compatible API at an own URL. URL, model and key are the secrets `{{secrets.LLM_BASE_URL}}`, `{{secrets.LLM_MODEL}}` and `{{secrets.LLM_API_KEY}}`, which the embedded runtime reads from the Spring properties `SECRET_LLM_*`; [`application.yaml`](src/main/resources/application.yaml) sets them from `llm.ollama`, so both routes use the same Ollama model. In the tests the connector talks to [`FakeLlm`](src/test/java/io/miragon/miravelo/damage/adapter/process/FakeLlm.java) instead.

## Cook it

Start Ollama with the model, and Camunda:

```bash
ollama pull qwen3.8:27b
docker compose -f stack/docker-compose.yml up -d --wait
```

Start the application. Both routes ask Ollama; no key is needed:

```bash
./mvnw spring-boot:run
```

To let Claude triage for the own worker instead (the connector keeps asking Ollama):

```bash
ANTHROPIC_API_KEY=<your key> ./mvnw spring-boot:run -Dspring-boot.run.profiles=anthropic
```

Another server with the OpenAI-compatible API takes the place of Ollama through `OLLAMA_BASE_URL`, `OLLAMA_MODEL` and `OLLAMA_API_KEY`.

Report a damage to each process:

```bash
for process in damageReportWorker damageReportAgent; do
  curl -X POST -H 'Content-Type: application/json' \
    -d "{\"processDefinitionId\": \"$process\", \"variables\": {\"contractId\": \"C-4711\", \"damageReport\": \"The rear brake is broken.\"}}" \
    http://localhost:8080/v2/process-instances
done
```

Open Operate at <http://localhost:8080/operate> and log in with `demo` / `demo`. Both instances end with a booked repair. In the worker process, `triageReason` says why; in the agent process, `agent` holds the agent's answer.

Then report `I crashed into a pole. The frame looks bent, I am not sure whether it can be fixed.` to `damageReportAgent`. The agent asks the service team, as in the screenshot above. Answer for the service team with the key of the user task from Operate:

```bash
curl -X POST -H 'Content-Type: application/json' \
  -d '{"variables": {"assessment": "The frame is cracked. Order a replacement bike."}}' \
  http://localhost:8080/v2/user-tasks/<user task key>/completion
```

The agent goes on from the answer and orders a replacement bike. Stop the stack with `docker compose -f stack/docker-compose.yml down -v`.

## Taste test

`./mvnw -B verify` tests each layer against the fake that fits it; no test needs Ollama or a key. For the process tests, Camunda Process Test starts Camunda in a container, and the application under test runs the real job workers and the real AI Agent connector against it.

- **Process, own worker:** [`DamageReportWorkerProcessTest`](src/test/java/io/miragon/miravelo/damage/adapter/process/DamageReportWorkerProcessTest.java) runs under the profile `fake` with `FakeDamageTriage`. The gateway follows each of the three decisions.
- **Process, AI Agent connector:** [`DamageReportAgentProcessTest`](src/test/java/io/miragon/miravelo/damage/adapter/process/DamageReportAgentProcessTest.java) runs the connector against [`FakeLlm`](src/test/java/io/miragon/miravelo/damage/adapter/process/FakeLlm.java), a WireMock server that answers each request to `/v1/chat/completions` with the next scripted answer, a tool call or a text, as server-sent events because the connector streams. The agent books a repair; the agent waits for the service team and follows its answer; the agent cannot handle the case, claims a repair it did not book, or answers without JSON, and the case goes to a person; the agent reaches its 10 model calls and the boundary event hands the case to a person. The tool results reach the model in the next request.
- **LLM adapters:** [`OllamaDamageTriageTest`](src/test/java/io/miragon/miravelo/damage/adapter/outbound/llm/OllamaDamageTriageTest.java) and [`AnthropicDamageTriageTest`](src/test/java/io/miragon/miravelo/damage/adapter/outbound/llm/AnthropicDamageTriageTest.java) call a WireMock server in the format of each API and check the request (key, JSON schema, damage report) and the decision they read back. An unknown or missing remedy becomes `SERVICE_TEAM`, a report cannot close its `<report>` block, and a failing call fails.
- **Profiles:** [`DamageTriageProfilesTest`](src/test/java/io/miragon/miravelo/damage/adapter/outbound/DamageTriageProfilesTest.java) checks that each profile activates exactly one adapter: Ollama without a profile, Claude with `anthropic`, the fake with `fake`.

## Take it home

- **Own job worker.** Copy the port `DamageTriage`, `adapter/outbound/llm` and `TriageDamageWorker`, plus `langchain4j`, `langchain4j-open-ai` and `langchain4j-anthropic` from `pom.xml`; drop the bean of a provider you do not use. Route on the decision with a gateway whose default flow goes to a person. Replace `Remedy` with your remedies.
- **AI Agent connector.** Add `spring-boot-starter-camunda-connectors` and `connector-agentic-ai` to run the connector in your application, or use the Connectors runtime of your cluster and keep only the model. In the Modeler, apply the template `AI Agent Sub-process` to an ad hoc sub-process. Put the gateway on `agent.responseJson` and the boundary event for the limit after it.
- **Tests.** Copy `FakeDamageTriage` with rules of your domain, `FakeLlm` and `@ProcessTest` for the process tests, the adapter tests for your provider, and add `camunda-process-test-spring` and `wiremock-standalone`.

| Setting | Default | Meaning |
| --- | --- | --- |
| `spring.profiles.active` | none | none: the own worker asks Ollama; `anthropic`: it asks Claude; `fake`: only for tests |
| `llm.ollama.base-url` | `OLLAMA_BASE_URL`, else `http://localhost:11434/v1` | Ollama, or another server with the OpenAI-compatible API, for both routes |
| `llm.ollama.model` | `OLLAMA_MODEL`, else `qwen3.8:27b` | model of both routes |
| `llm.ollama.api-key` | `OLLAMA_API_KEY`, else `ollama` | key; Ollama ignores it, the connector requires one |
| `llm.anthropic.base-url`, `llm.anthropic.model`, `llm.anthropic.api-key` | `ANTHROPIC_BASE_URL`, `ANTHROPIC_MODEL` (else `claude-haiku-5-5`), `ANTHROPIC_API_KEY` | the profile `anthropic` |
| `SECRET_LLM_BASE_URL`, `SECRET_LLM_MODEL`, `SECRET_LLM_API_KEY` | `llm.ollama.*` | the connector secrets `{{secrets.LLM_*}}` |
| `camunda.client.*` | `localhost:8080` and `26500` | the Camunda cluster |
| `data.limits.maxModelCalls` | 10 in the model | model calls before `AGENT_LIMIT_REACHED` |

## Kitchen notes

- **The JSON response format can stop tool calls.** With `Response format: JSON` and a schema, `qwen3.8:27b` on Ollama called no tool and answered "booked a repair" without having booked one. With the text format, `Parse text as JSON` and the JSON shape in the system prompt, it called the tools. The model uses the second way.
- **Trust the process data, not the summary.** The agent's `handled` and `summary` are model text. The gateway checks the order ids the tools wrote, and a test shows that an agent claiming a repair it did not book lands with a person.
- **Guard the condition against any answer.** An answer that is no JSON has no `responseJson`, and a model may send `"true"` for `true`. The condition starts with `agent.responseJson.handled instance of boolean`, so such answers take the default flow instead of raising an incident.
- **The limit is an incident unless you catch it.** `MAXIMUM_NUMBER_OF_MODEL_CALLS_REACHED` fails the job. The error expression maps it to a BPMN error, and the boundary event `Agent limit reached` catches it.
- **Connector secrets need the prefix `SECRET_`.** Since Camunda 8.9 the environment secret provider reads only names with that prefix. The embedded runtime reads them from the Spring environment, so `application.yaml` defines `SECRET_LLM_*` from `llm.*`.
- **`openai` in the code and the model means the protocol.** LangChain4j's `OpenAiChatModel` and the connector's `provider.type` `openai` with the backend `custom` speak the OpenAI-compatible API. Here they talk to Ollama; nothing goes to OpenAI unless you point `llm.ollama.base-url` there.
- **The connector refuses an empty API key.** The custom endpoint needs a key even for Ollama, so `llm.ollama.api-key` defaults to `ollama`.
- **The connector streams the model's answer.** A fake API has to answer with server-sent events and send the usage in a chunk of its own with empty `choices`; the `openai-java` client fails with "`choices` is required" otherwise.
- **A tool passes on only what it maps.** The agent sees `toolCallResult`; the gateway after the sub-process needs `repairOrderId` and `replacementOrderId`, so `Book repair` and `Order replacement bike` map those out as well.
- **Customer text is data, not task.** The damage report goes into a `<report>` block of the user prompt and of the worker's prompt, without its angle brackets, so it cannot close the block. That limits prompt injection, but does not stop it: the services behind the tools must still check what they are asked to do.
- **Inbound connectors are off.** The application runs only outbound connectors; `camunda.connector.polling.enabled: false` also keeps the inbound importer from failing before Camunda Process Test has connected the client.
- **The tools keep the id convention.** The id of an activity inside the ad hoc sub-process is the tool name the model sees, so `serviceTask_lookUpContract` reaches the model as is. Tool names may hold letters, digits, `_` and `-`, so the convention of [`.bpmnlintrc`](.bpmnlintrc) fits; the documentation of each tool tells the model what it does.
- **The connector's job type breaks the topic scheme.** The job workers have camelCase job types such as `bookRepair`, but the AI Agent Sub-process listens on `io.camunda.agenticai:aiagent:subprocess:2`, which Camunda fixes. `.bpmnlintrc` reports `worker-topic-naming` as a warning instead of an error for this reason.
- **Connector secrets stay in the `{{secrets.*}}` format.** The linter suggests `camunda.secrets.*` from 8.10 on, but that format lets the engine resolve the secret from its own store, while this recipe reads them in the embedded connector runtime from `SECRET_LLM_*`. The three warnings stay.
- **Use the 8.10 templates.** Camunda 8.10 has new AI Agent templates (`.v2`) with new job types; models from earlier versions keep the legacy job type `io.camunda.agenticai:aiagent-job-worker:1` until you apply the new template.
- **Without Ollama, no decision.** Ollama has to run with the model pulled; otherwise the jobs fail, are retried and end in an incident. There is no fallback to the fake: it sits in `src/test`, so a deployment cannot decide by keywords.
- **The fake proves the process, not the prompt.** `FakeDamageTriage` only matches keywords. Try the prompt against Ollama or Claude before you rely on it.
- **A profile with an LLM fails fast without its settings.** The adapter builds its client at startup, so a missing key under the profile `anthropic` stops the application instead of failing in the first job.
- **Demo only:** the stack with H2 in memory, an unprotected API and the `demo` user, and the services, which only log and return fixed values.

## Variations

The AI Agent Task puts the same connector on a service task, with its tools in a separate ad hoc sub-process and the loop between them drawn in the model; choose it when you want to see or change each step of that loop. The same damage report on CIB seven, with an own delegate and CIB seven's AI Agent connector, is [`cibseven-agentic-orchestration`](../../cibseven/agentic-orchestration/README.md).
