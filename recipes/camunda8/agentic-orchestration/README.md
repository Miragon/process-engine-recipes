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

You need a JDK 21 and Docker or Podman with Compose. The own worker runs without any LLM on a fake by default. The AI Agent connector needs an LLM with an OpenAI-compatible API: an OpenAI API key, or a local [Ollama](https://ollama.com) with a model that can call tools. The recipe was tried with `qwen3.8:27b` on Ollama. `./mvnw` downloads Maven. The process tests start Camunda in a container through [Camunda Process Test](https://docs.camunda.io/docs/apis-tools/testing/getting-started/) and need no LLM: WireMock 3.13.2 plays the APIs. Versions are pinned in [`pom.xml`](pom.xml) and [`stack/docker-compose.yml`](stack/docker-compose.yml).

## How it works

A customer reports damage to a leased bike. The process looks at the leasing contract and either books a repair, orders a replacement bike, or asks the service team. The same four activities exist in two processes, one per way to plug in the agent. One Spring Boot application runs the job workers and, embedded, the connector runtime with the AI Agent connector.

| | Own job worker | AI Agent connector |
| --- | --- | --- |
| Model | [`damage-report-worker.bpmn`](src/main/resources/bpmn/damage-report-worker.bpmn) | [`damage-report-agent.bpmn`](src/main/resources/bpmn/damage-report-agent.bpmn) |
| Who calls the LLM | [`ChooseNextStepWorker`](src/main/java/io/miragon/miravelo/damage/adapter/inbound/camunda/ChooseNextStepWorker.java) through the port [`NextStepAdvisor`](src/main/java/io/miragon/miravelo/damage/application/port/outbound/NextStepAdvisor.java) and the adapter of the active Spring profile | the AI Agent Sub-process (`io.camunda.agenticai:aiagent:subprocess:2`) on an ad hoc sub-process |
| What the agent decides | one value, `nextStep`, from a fixed list (JSON schema) | which activity of the sub-process to start, again after every result, and when the work is done |
| Who routes | the exclusive gateway `Next step?` | the agent; the activities inside are its tools |
| Hand-off to a person | the gateway's default flow to `Assess damage` | the tool `assessDamage` (a user task), and `Review agent result` when the agent does not handle the case or reaches its limit |
| Audit trail | `nextStep` and `nextStepReason` in Operate | `agentContext` with the conversation, and `agent.responseJson` |

**Own job worker.** `Look up contract` writes `coverage`. `Choose next step` asks the advisor for a `NextStepDecision`: one of `BOOK_REPAIR`, `ORDER_REPLACEMENT_BIKE` or `ASK_SERVICE_TEAM`, and a reason. The gateway routes on it. An answer of the model that names no valid step becomes `ASK_SERVICE_TEAM` in the adapter, and the gateway's default flow goes to the service team as well, so a doubtful case lands with a person. A failing call to the model fails the job: Camunda retries it and shows an incident. The agent decides once; the process model decides everything else.

**AI Agent connector.** The sub-process `Handle damage report` is an ad hoc sub-process with the [AI Agent Sub-process](https://docs.camunda.io/docs/components/connectors/out-of-the-box-connectors/agentic-ai-aiagent-subprocess/) of Camunda 8.10 (template `io.camunda.connectors.agenticai.ai-agent-subprocess.v2`). Each activity inside is a tool: its id is the tool's name, its documentation the description, `fromAi(toolCall.<name>, "<description>")` in an input mapping a parameter, and the output `toolCallResult` what it returns. The engine starts the activities the agent asks for and gives the agent their results. A user task makes the agent wait until a person completes it. The agent answers with a JSON object `{"handled": ..., "summary": ...}`. The gateway after the sub-process does not take the agent's word for it: it accepts `handled` true only when `repairOrderId` or `replacementOrderId` is set, which only the tools write. Anything else, also an answer that is no JSON or a `handled` that is no boolean, goes to `Review agent result`. After 10 model calls the connector raises `MAXIMUM_NUMBER_OF_MODEL_CALLS_REACHED`; the error expression turns it into the BPMN error `AGENT_LIMIT_REACHED`, and a boundary event sends the case to the same person.

**Fake, test and production.** The own worker knows the LLM only through the port `NextStepAdvisor`, so the Spring profile picks the adapter:

| Profile | Adapter of `NextStepAdvisor` | Calls |
| --- | --- | --- |
| none (default) | [`FakeNextStepAdvisor`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/fake/FakeNextStepAdvisor.java) | nothing: it decides by keywords in the report, the same way on every run, and says `Fake advisor:` in its reason |
| `openai` | [`LlmNextStepAdvisor`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/llm/LlmNextStepAdvisor.java) with an OpenAI chat model | an OpenAI-compatible API (`llm.openai`): OpenAI, a local Ollama or a gateway |
| `anthropic` | [`LlmNextStepAdvisor`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/llm/LlmNextStepAdvisor.java) with an Anthropic chat model | the Anthropic API (`llm.anthropic`) |

[`LlmAdvisorConfiguration`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/llm/LlmAdvisorConfiguration.java) builds the LangChain4j chat model per profile. Both ask for the answer as JSON schema, share the prompt in [`NextStepAssistant`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/llm/NextStepAssistant.java) and read it into [`ModelDecision`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/llm/ModelDecision.java), apart from the domain. The connector has no port: it is the adapter, and Camunda ships it. The model configures it for the OpenAI-compatible API in `llm.openai`, through the secrets `{{secrets.LLM_BASE_URL}}`, `{{secrets.LLM_MODEL}}` and `{{secrets.LLM_API_KEY}}`, which the embedded runtime reads from the Spring properties `SECRET_LLM_*` in [`application.yaml`](src/main/resources/application.yaml). Locally that is a real model, such as Ollama; in the tests it is [`FakeLlm`](src/test/java/io/miragon/miravelo/damage/adapter/process/FakeLlm.java). To run the agent on Claude, set the connector's `provider.type` to `anthropic` in the model; the provider is part of the model, not of a profile.

## Cook it

Start Camunda:

```bash
docker compose -f stack/docker-compose.yml up -d --wait
```

Start the application without a key, with the fake advisor for the own worker and a local Ollama for the connector:

```bash
ollama pull qwen3.8:27b
OPENAI_BASE_URL=http://localhost:11434/v1 OPENAI_MODEL=qwen3.8:27b ./mvnw spring-boot:run
```

or with OpenAI for both routes:

```bash
OPENAI_API_KEY=<your key> ./mvnw spring-boot:run -Dspring-boot.run.profiles=openai
```

or with Claude for the own worker (the connector still uses `llm.openai`):

```bash
ANTHROPIC_API_KEY=<your key> OPENAI_BASE_URL=http://localhost:11434/v1 OPENAI_MODEL=qwen3.8:27b \
  ./mvnw spring-boot:run -Dspring-boot.run.profiles=anthropic
```

Report a damage to each process:

```bash
for process in damageReportWorker damageReportAgent; do
  curl -X POST -H 'Content-Type: application/json' \
    -d "{\"processDefinitionId\": \"$process\", \"variables\": {\"contractId\": \"C-4711\", \"damageReport\": \"The rear brake is broken.\"}}" \
    http://localhost:8080/v2/process-instances
done
```

Open Operate at <http://localhost:8080/operate> and log in with `demo` / `demo`. Both instances end with a booked repair. In the worker process, `nextStepReason` says why, and starts with `Fake advisor:` without a profile; in the agent process, `agent` holds the agent's answer.

Then report `I crashed into a pole. The frame looks bent, I am not sure whether it can be fixed.` to `damageReportAgent`. The agent asks the service team, as in the screenshot above. Answer for the service team with the key of the user task from Operate:

```bash
curl -X POST -H 'Content-Type: application/json' \
  -d '{"variables": {"assessment": "The frame is cracked. Order a replacement bike."}}' \
  http://localhost:8080/v2/user-tasks/<user task key>/completion
```

The agent goes on from the answer and orders a replacement bike. Stop the stack with `docker compose -f stack/docker-compose.yml down -v`.

## Taste test

`./mvnw -B verify` tests each layer against the fake that fits it. For the process tests, Camunda Process Test starts Camunda in a container, and the application under test runs the real job workers and the real AI Agent connector against it.

- **Process, own worker:** [`DamageReportWorkerProcessTest`](src/test/java/io/miragon/miravelo/damage/adapter/process/DamageReportWorkerProcessTest.java) runs with `FakeNextStepAdvisor`, the adapter of the default profile. The gateway follows each of the three decisions.
- **Process, AI Agent connector:** [`DamageReportAgentProcessTest`](src/test/java/io/miragon/miravelo/damage/adapter/process/DamageReportAgentProcessTest.java) runs the connector against [`FakeLlm`](src/test/java/io/miragon/miravelo/damage/adapter/process/FakeLlm.java), a WireMock server that answers each request to `/v1/chat/completions` with the next scripted answer, a tool call or a text, as server-sent events because the connector streams. The agent books a repair; the agent waits for the service team and follows its answer; the agent cannot handle the case, claims a repair it did not book, or answers without JSON, and the case goes to a person; the agent reaches its 10 model calls and the boundary event hands the case to a person. The tool results reach the model in the next request.
- **LLM adapters:** [`OpenAiNextStepAdvisorTest`](src/test/java/io/miragon/miravelo/damage/adapter/outbound/llm/OpenAiNextStepAdvisorTest.java) and [`AnthropicNextStepAdvisorTest`](src/test/java/io/miragon/miravelo/damage/adapter/outbound/llm/AnthropicNextStepAdvisorTest.java) call a WireMock server in the format of each API and check the request (key, JSON schema, damage report) and the decision they read back. An unknown or missing step becomes `ASK_SERVICE_TEAM`, a report cannot close its `<report>` block, and a failing call fails.
- **Fake and profiles:** [`FakeNextStepAdvisorTest`](src/test/java/io/miragon/miravelo/damage/adapter/outbound/fake/FakeNextStepAdvisorTest.java) checks the keyword rules; [`NextStepAdvisorProfilesTest`](src/test/java/io/miragon/miravelo/damage/adapter/outbound/NextStepAdvisorProfilesTest.java) checks that each profile activates exactly one adapter.

## Take it home

- **Own job worker.** Copy the port `NextStepAdvisor`, the adapters in `adapter/outbound` and `ChooseNextStepWorker`, plus `langchain4j`, `langchain4j-open-ai` and `langchain4j-anthropic` from `pom.xml`; drop the adapter of a provider you do not use. Route on the decision with a gateway whose default flow goes to a person. Replace `NextStep` with your steps and the fake's keywords with rules of your domain.
- **AI Agent connector.** Add `spring-boot-starter-camunda-connectors` and `connector-agentic-ai` to run the connector in your application, or use the Connectors runtime of your cluster and keep only the model. In the Modeler, apply the template `AI Agent Sub-process` to an ad hoc sub-process. Put the gateway on `agent.responseJson` and the boundary event for the limit after it.
- **Tests.** Copy `FakeLlm` and `@ProcessTest` for the process tests, the adapter tests for your provider, and add `camunda-process-test-spring` and `wiremock-standalone`.

| Setting | Default | Meaning |
| --- | --- | --- |
| `spring.profiles.active` | none | `openai` or `anthropic` puts the own worker on that API; none keeps it on the fake |
| `llm.openai.base-url` | `OPENAI_BASE_URL`, else `https://api.openai.com/v1` | OpenAI-compatible endpoint of the connector and of the profile `openai` |
| `llm.openai.model` | `OPENAI_MODEL`, else `gpt-6-luna` | model of the connector and of the profile `openai` |
| `llm.openai.api-key` | `OPENAI_API_KEY`, else `no-key` | key of the connector and of the profile `openai` |
| `llm.anthropic.base-url`, `llm.anthropic.model`, `llm.anthropic.api-key` | `ANTHROPIC_BASE_URL`, `ANTHROPIC_MODEL` (else `claude-haiku-5-5`), `ANTHROPIC_API_KEY` | the profile `anthropic` |
| `SECRET_LLM_BASE_URL`, `SECRET_LLM_MODEL`, `SECRET_LLM_API_KEY` | `llm.openai.*` | the connector secrets `{{secrets.LLM_*}}` |
| `camunda.client.*` | `localhost:8080` and `26500` | the Camunda cluster |
| `data.limits.maxModelCalls` | 10 in the model | model calls before `AGENT_LIMIT_REACHED` |

## Kitchen notes

- **The JSON response format can stop tool calls.** With `Response format: JSON` and a schema, `qwen3.8:27b` on Ollama called no tool and answered "booked a repair" without having booked one. With the text format, `Parse text as JSON` and the JSON shape in the system prompt, it called the tools. The model uses the second way.
- **Trust the process data, not the summary.** The agent's `handled` and `summary` are model text. The gateway checks the order ids the tools wrote, and a test shows that an agent claiming a repair it did not book lands with a person.
- **Guard the condition against any answer.** An answer that is no JSON has no `responseJson`, and a model may send `"true"` for `true`. The condition starts with `agent.responseJson.handled instance of boolean`, so such answers take the default flow instead of raising an incident.
- **The limit is an incident unless you catch it.** `MAXIMUM_NUMBER_OF_MODEL_CALLS_REACHED` fails the job. The error expression maps it to a BPMN error, and the boundary event `Agent limit reached` catches it.
- **Connector secrets need the prefix `SECRET_`.** Since Camunda 8.9 the environment secret provider reads only names with that prefix. The embedded runtime reads them from the Spring environment, so `application.yaml` defines `SECRET_LLM_*` from `llm.*`.
- **The connector refuses an empty API key.** The custom OpenAI endpoint needs a key even for Ollama, so `llm.openai.api-key` defaults to `no-key`.
- **The connector streams the model's answer.** A fake API has to answer with server-sent events and send the usage in a chunk of its own with empty `choices`; the `openai-java` client fails with "`choices` is required" otherwise.
- **A tool passes on only what it maps.** The agent sees `toolCallResult`; the gateway after the sub-process needs `repairOrderId` and `replacementOrderId`, so `Book repair` and `Order replacement bike` map those out as well.
- **Customer text is data, not task.** The damage report goes into a `<report>` block of the user prompt and of the worker's prompt, without its angle brackets, so it cannot close the block. That limits prompt injection, but does not stop it: the services behind the tools must still check what they are asked to do.
- **Inbound connectors are off.** The application runs only outbound connectors; `camunda.connector.polling.enabled: false` also keeps the inbound importer from failing before Camunda Process Test has connected the client.
- **Use the 8.10 templates.** Camunda 8.10 has new AI Agent templates (`.v2`) with new job types; models from earlier versions keep the legacy job type `io.camunda.agenticai:aiagent-job-worker:1` until you apply the new template.
- **The fake decides, it does not think.** `FakeNextStepAdvisor` only matches keywords, so a run without a profile proves the process, not the prompt. Try the prompt with the profile `openai` or `anthropic` before you rely on it.
- **Without a profile, the fake decides, also in a deployment.** It logs a warning at startup; set the profile wherever a real decision is wanted.
- **A profile with an LLM fails fast without its settings.** The adapter builds its client at startup, so a missing key under the profile `anthropic` stops the application instead of failing in the first job.
- **Demo only:** the stack with H2 in memory, an unprotected API and the `demo` user, and the services, which only log and return fixed values.

## Variations

The AI Agent Task puts the same connector on a service task, with its tools in a separate ad hoc sub-process and the loop between them drawn in the model; choose it when you want to see or change each step of that loop. The same damage report on CIB seven, with an own delegate and CIB seven's AI Agent connector, is [`cibseven-agentic-orchestration`](../../cibseven/agentic-orchestration/README.md).
