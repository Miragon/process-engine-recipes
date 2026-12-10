# cibseven-agentic-orchestration

An AI agent can decide what happens next in a case, but the process still needs control, an audit trail and a way to hand the case to a person. This recipe lets an AI agent choose the next step of a BPMN process while the engine keeps process control, the audit trail and the hand-off to people, once with an own delegate and once with the AI Agent connector.

**Serves:** Java developers who want to put an LLM into a CIB seven process without giving up control of it.

![Cockpit shows the damage report process: the agent looked up the contract and now waits on the user task Assess damage inside its ad hoc sub-process; agentOutput_outcome is waiting](images/agent-waits-for-service-team.png)

## Ingredients

| Component | Version |
| --- | --- |
| CIB seven | 3.0.0 |
| Spring Boot | 4.1.3 |
| Java | 21 |
| [`cibseven-connect-ai-agent`](https://docs.cibseven.org/manual/latest/reference/connect/ai-agent-connector/) | 3.0.0 |
| [LangChain4j](https://docs.langchain4j.dev) | 1.16.3 |
| [bpmn-to-code](https://github.com/Miragon/bpmn-to-code) | 7.1.0 |

You need a JDK 21 and [Ollama](https://ollama.com) with a model that can call tools, by default `qwen3.8:27b`. Ollama answers for both routes; Claude is the alternative for the own delegate. `./mvnw` downloads Maven, and the engine runs on an in-memory H2 database. The tests need no LLM: WireMock 3.13.2 plays the APIs. Versions are pinned in [`pom.xml`](pom.xml).

## How it works

A customer reports damage to a leased bike. The process looks at the leasing contract and either books a repair, orders a replacement bike, or asks the service team. The same four activities exist in two processes, one per way to plug in the agent:

| | Own delegate | AI Agent connector |
| --- | --- | --- |
| Model | [`damage-report-delegate.bpmn`](src/main/resources/bpmn/damage-report-delegate.bpmn) | [`damage-report-agent.bpmn`](src/main/resources/bpmn/damage-report-agent.bpmn) |
| Who calls the LLM | [`TriageDamageDelegate`](src/main/java/io/miragon/miravelo/damage/adapter/inbound/cibseven/TriageDamageDelegate.java) through the port [`DamageTriage`](src/main/java/io/miragon/miravelo/damage/application/port/outbound/DamageTriage.java) and the adapter of the active Spring profile | the `cibseven-ai-agent` connector on an ad hoc sub-process |
| What the agent decides | one value, `nextStep`, from a fixed list (JSON schema) | which activity of the sub-process to start, again after every result, and when the work is done |
| Who routes | the exclusive gateway `Next step?` | the agent; the activities inside are its tools |
| Hand-off to a person | the gateway's default flow to `Assess damage` | the tool `userTask_assessDamage` (a user task), and `Review agent result` when the agent does not complete |
| Audit trail | `nextStep` and `triageReason` in the history | the chat log, one variable `cibseven-connect-ai-agent_<sub-process id>~<n>` per model call, and `agentOutput_outcome` |

**Own delegate.** `Look up contract` writes `coverage`. `Triage damage` asks the port `DamageTriage` for a `TriageDecision`: one of `REPAIR`, `REPLACEMENT_BIKE` or `SERVICE_TEAM`, and a reason. The gateway routes on it. An answer of the model that names no valid next step becomes `SERVICE_TEAM` in the adapter, and the gateway's default flow goes to the service team as well, so a doubtful case lands with a person. A failing call to the model fails the job: the engine retries it and shows an incident. The agent decides once; the process model decides everything else.

**AI Agent connector.** The sub-process `Handle damage report` is an ad hoc sub-process with the connector of [`cibseven-connect-ai-agent`](https://docs.cibseven.org/manual/latest/user-guide/process-engine/agentic-ad-hoc-subprocess/). Each activity inside without an incoming flow is a tool: its id is the tool's name, its documentation the description, `${toolParameter(...)}` in an input mapping a parameter, and `adHocResultVariables` what it returns. The engine runs every model call as a job (`agentic-ad-hoc-turn`) and starts the activities the agent asks for. A user task makes the agent wait; when the person completes it, the agent gets a new turn. The agent ends the work with its built-in tool `completeScope`. The gateway after the sub-process does not take the agent's word for it: it accepts the outcome `completed` only when `repairOrderId` or `replacementOrderId` is set, which only the delegates behind the tools write. An agent that stops without completing, completes without an order, or runs into its limits (`maxTurns` 5, `maxModelCalls` 10), goes to `Review agent result`.

**Ollama, Claude and the fake.** The own delegate knows the LLM only through the port `DamageTriage`, so the Spring profile picks its adapter:

| Profile | Adapter of `DamageTriage` | Calls |
| --- | --- | --- |
| none: operation | [`LlmDamageTriage`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/llm/LlmDamageTriage.java) with LangChain4j's `OpenAiChatModel` | Ollama (`llm.ollama`), through the OpenAI-compatible API it serves under `/v1` |
| `anthropic`: the alternative | [`LlmDamageTriage`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/llm/LlmDamageTriage.java) with LangChain4j's `AnthropicChatModel` | Claude through the Anthropic API (`llm.anthropic`) |
| `fake`: tests only | [`FakeDamageTriage`](src/test/java/io/miragon/miravelo/damage/adapter/outbound/fake/FakeDamageTriage.java), in `src/test` | nothing: it decides by keywords in the report, the same way on every run |

`OpenAi` in `OpenAiChatModel` names the protocol, not the provider: Ollama, vLLM, OpenRouter and OpenAI itself all serve it, and no request goes to OpenAI unless `llm.ollama.base-url` points there. [`LlmDamageTriageConfiguration`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/llm/LlmDamageTriageConfiguration.java) builds the chat model per profile. Both ask for the answer as JSON schema, share the prompt in [`DamageTriageAssistant`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/llm/DamageTriageAssistant.java) and read it into [`ModelDecision`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/llm/ModelDecision.java), apart from the domain.

The connector has no port: it is the adapter, and CIB seven ships it. It speaks the OpenAI-compatible API, and the model points it at Ollama through `${environment.getProperty('llm.ollama.base-url')}` and `${environment.getProperty('llm.ollama.model')}`, so both routes use the same Ollama model. In the tests it talks to [`FakeLlm`](src/test/java/io/miragon/miravelo/damage/adapter/process/FakeLlm.java) instead.

## Cook it

Start Ollama with the model, then the application. Both routes ask Ollama; no key is needed:

```bash
ollama pull qwen3.8:27b
./mvnw spring-boot:run
```

To let Claude triage for the own delegate instead (the connector keeps asking Ollama):

```bash
ANTHROPIC_API_KEY=<your key> ./mvnw spring-boot:run -Dspring-boot.run.profiles=anthropic
```

Another server with the OpenAI-compatible API takes the place of Ollama through `OLLAMA_BASE_URL`, `OLLAMA_MODEL` and `OLLAMA_API_KEY`.

Report a damage to each process:

```bash
for key in damageReportDelegate damageReportAgent; do
  curl -X POST -H 'Content-Type: application/json' \
    -d '{"variables": {"contractId": {"value": "C-4711"}, "damageReport": {"value": "The rear brake is broken."}}}' \
    http://localhost:8080/engine-rest/process-definition/key/$key/start
done
```

Open the CIB seven Cockpit at <http://localhost:8080/webapp> and log in with `demo` / `demo`. Both instances end after a few seconds with a booked repair. In the delegate process, `triageReason` says why; in the agent process, `agentOutput` sums up what the agent did.

Then report `I crashed into a pole. The frame looks bent, I am not sure whether it can be fixed.` to `damageReportAgent`. The agent asks the service team, as in the screenshot above. Open `Assess damage` in the Tasklist, read the agent's question, fill in the assessment and complete it. The agent gets a new turn and goes on from your answer.

## Taste test

`./mvnw -B verify` tests each layer against the fake that fits it; no test needs Ollama or a key:

- **Process, own delegate:** [`DamageReportDelegateProcessTest`](src/test/java/io/miragon/miravelo/damage/adapter/process/DamageReportDelegateProcessTest.java) runs the model on the embedded engine with the real delegates, under the profile `fake` with `FakeDamageTriage`. The gateway follows each of the three decisions. It takes the process id and the element ids from the [Process API](src/main/java/io/miragon/miravelo/damage/adapter/process) that bpmn-to-code generates from the model, so a renamed element breaks the build, not the test run.
- **Process, AI Agent connector:** [`DamageReportAgentProcessTest`](src/test/java/io/miragon/miravelo/damage/adapter/process/DamageReportAgentProcessTest.java) runs the real connector against [`FakeLlm`](src/test/java/io/miragon/miravelo/damage/adapter/process/FakeLlm.java), a WireMock server that answers each request to `/v1/chat/completions` with the next scripted answer: a tool call or a text. The agent books a repair and completes; the agent waits for the service team and gets its answer in the next model call; the agent stops without completing, or completes without a booking, and the case goes to a person. The damage report reaches the model as process data, not as part of its task.
- **LLM adapters:** [`OllamaDamageTriageTest`](src/test/java/io/miragon/miravelo/damage/adapter/outbound/llm/OllamaDamageTriageTest.java) and [`AnthropicDamageTriageTest`](src/test/java/io/miragon/miravelo/damage/adapter/outbound/llm/AnthropicDamageTriageTest.java) call a WireMock server in the format of each API and check the request (key, JSON schema, damage report) and the decision they read back. An unknown or missing next step becomes `SERVICE_TEAM`, a report cannot close its `<report>` block, and a failing call fails.
- **Profiles:** [`DamageTriageProfilesTest`](src/test/java/io/miragon/miravelo/damage/adapter/outbound/DamageTriageProfilesTest.java) checks that each profile activates exactly one adapter: Ollama without a profile, Claude with `anthropic`, the fake with `fake`.

The job executor is off. [`ProcessJobs`](src/test/java/io/miragon/miravelo/damage/adapter/process/ProcessJobs.java) runs the due jobs and runs a tool's job before the agent's next step, so every test reads the same conversation.

## Take it home

- **Own delegate.** Copy the port `DamageTriage`, `adapter/outbound/llm` and `TriageDamageDelegate`, plus `langchain4j`, `langchain4j-open-ai` and `langchain4j-anthropic` from `pom.xml`; drop the bean of a provider you do not use. Put the decision on a service task with `asyncBefore`, so the model call runs in a job, and route on it with a gateway whose default flow goes to a person. Replace `NextStep` with your next steps.
- **AI Agent connector.** Add `cibseven-engine-plugin-connect` and `cibseven-connect-ai-agent`; the Spring Boot starter registers the Connect plugin, and the connector jar brings the engine plugin for the agentic sub-process. In the Modeler, choose the template `CIB seven AI Agent (ad hoc sub process)` from `element-templates/cibseven-ai-agent-adhoc.json` in the connector jar. Put the gateway on `agentOutput_outcome` after it.
- **Tests.** Copy `FakeDamageTriage` with rules of your domain, `FakeLlm`, `ProcessJobs` and `@ProcessTest` for the process tests, the adapter tests for your provider, and add `wiremock-standalone`.

| Setting | Default | Meaning |
| --- | --- | --- |
| `spring.profiles.active` | none | none: the own delegate asks Ollama; `anthropic`: it asks Claude; `fake`: only for tests |
| `llm.ollama.base-url` | `OLLAMA_BASE_URL`, else `http://localhost:11434/v1` | Ollama, or another server with the OpenAI-compatible API, for both routes |
| `llm.ollama.model` | `OLLAMA_MODEL`, else `qwen3.8:27b` | model of both routes |
| `llm.ollama.api-key` | `OLLAMA_API_KEY`, else `ollama` | key of the own delegate; Ollama ignores it, and the connector reads `OPENAI_API_KEY` itself |
| `llm.ollama.timeout` | `OLLAMA_TIMEOUT`, else `3m` | how long the own delegate waits for one answer; raise it for a large model on a CPU |
| `llm.anthropic.base-url`, `llm.anthropic.model`, `llm.anthropic.api-key` | `ANTHROPIC_BASE_URL`, `ANTHROPIC_MODEL` (else `claude-haiku-5-5`), `ANTHROPIC_API_KEY` | the profile `anthropic` |
| `cibseven.agentic.maxModelCalls`, `cibseven.agentic.maxTurns` | 10, 5 in the model | limits of the agent, as properties of the sub-process |

## Kitchen notes

- **The agentic ad hoc sub-process is beta in CIB seven 3.0.** CIB's documentation says not to use it in production yet. The own delegate needs no beta feature.
- **Camunda 7 tools reject the model.** Camunda 7.24 cannot run an ad hoc sub-process, so `bpmn validate` and Camunda 7 linters report `damage-report-agent.bpmn` as not deployable. CIB seven 3.0 deploys and runs it.
- **The connector reads its endpoint only from the environment.** `OPENAI_BASE_URL` is not a system property, so a test cannot set it. The model passes `baseUrl` and `model` from Spring's `environment` bean instead, so the tests can point it at `FakeLlm` through `llm.ollama.base-url`.
- **`openai` in the code means the protocol.** LangChain4j's `OpenAiChatModel` and the connector speak the OpenAI-compatible API. Here they talk to Ollama, which needs no key; nothing goes to OpenAI unless you point `llm.ollama.base-url` there. For a server that needs a key, the connector sends `OPENAI_API_KEY` only to the endpoint in `OPENAI_BASE_URL`, so set both environment variables as well.
- **Without `asyncBefore` the first turn runs in the caller's transaction.** The request that starts the process waits for the model. `asyncBefore` on the sub-process and on `Triage damage` moves the model calls into jobs, with retries and an incident when the provider is down.
- **An ended sub-process is not a finished job.** The sub-process also ends when the agent answers without `completeScope` or hits a limit, and `completeScope` itself is only the agent's claim. The gateway checks both `agentOutput_outcome` and the order ids the delegates wrote; a test shows that an agent completing without a booking lands with a person.
- **No generated Process API for the agent route.** bpmn-to-code 7.1.0 reads a CIB seven model with the Camunda 7 model API, which has no ad hoc sub-process, so it generates the API of `damage-report-delegate.bpmn` only. `DamageReportAgentProcessTest` names its elements by string id.
- **The tools keep the id convention.** The id of an activity inside the ad hoc sub-process is the tool name the model sees, so `serviceTask_lookUpContract` reaches the model as is. Tool names may hold letters, digits, `_` and `-`, at most 64 characters, so the convention of [`.bpmnlintrc`](.bpmnlintrc) fits; the documentation of each tool tells the model what it does.
- **Every model call and every tool commits on its own.** The strict bpmnlint rules ask for `asyncBefore` on the start event and on the tasks that call other systems, and `asyncAfter` on the user tasks. Then a request that starts a process or completes a task returns at once, and a failure rolls back only the step that failed.
- **Return text or numbers from tools.** Dates, JSON and objects reach the agent only as a type placeholder. Name what a tool returns in `adHocResultVariables`, also for a user task, where the connector would otherwise take the form fields.
- **Customer text is data, not task.** The damage report goes into `contextVariables`, not into `message`, and into a `<report>` block in the delegate's prompt, without its angle brackets, so it cannot close the block. That limits prompt injection, but does not stop it: the services behind the tools must still check what they are asked to do.
- **The agent may see a tool still running.** `Book repair` is `asyncBefore`, so a failing workshop call does not repeat the model call. The agent's next step may run before that job and see the tool as `waiting`; the agent then gets a new turn when the tool finishes.
- **The chat log is serialized Java in the Community Edition.** Cockpit shows `cibseven-connect-ai-agent_*` as Object values; the Agent Chat tab that renders them is Enterprise only.
- **Keep LangChain4j on the connector's version.** Both routes share one LangChain4j on the classpath; Dependabot ignores it for this reason.
- **Without Ollama, no decision.** Ollama has to run with the model pulled; otherwise the jobs fail, are retried and end in an incident. There is no fallback to the fake: it sits in `src/test`, so a deployment cannot decide by keywords.
- **The fake proves the process, not the prompt.** `FakeDamageTriage` only matches keywords. Try the prompt against Ollama or Claude before you rely on it.
- **A profile with an LLM fails fast without its settings.** The adapter builds its client at startup, so a missing key under the profile `anthropic` stops the application instead of failing in the first job.
- **Demo only:** the `demo` user, the JWT secret of the web client in `application.yaml`, the in-memory H2 database and the services, which only log and return fixed values.

## Variations

The connector also works on a plain service task, the AI Agent service task, with Java `@Tool` classes or MCP servers as tools. Choose it when the model answers in one go and no tool waits for a person. A recipe for agentic orchestration on Camunda 8 follows ([#269](https://github.com/Miragon/process-engine-recipes/issues/269)).
