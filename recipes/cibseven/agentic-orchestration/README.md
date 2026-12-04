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

You need a JDK 21. The own delegate runs without any LLM on a fake by default. The AI Agent connector needs an LLM with an OpenAI-compatible API: an OpenAI API key, or a local [Ollama](https://ollama.com) with a model that can call tools. The recipe was tried with `qwen3.8:27b` on Ollama. `./mvnw` downloads Maven, and the engine runs on an in-memory H2 database. The tests need no LLM: WireMock 3.13.2 plays the APIs. Versions are pinned in [`pom.xml`](pom.xml).

## How it works

A customer reports damage to a leased bike. The process looks at the leasing contract and either books a repair, orders a replacement bike, or asks the service team. The same four activities exist in two processes, one per way to plug in the agent:

| | Own delegate | AI Agent connector |
| --- | --- | --- |
| Model | [`damage-report-delegate.bpmn`](src/main/resources/bpmn/damage-report-delegate.bpmn) | [`damage-report-agent.bpmn`](src/main/resources/bpmn/damage-report-agent.bpmn) |
| Who calls the LLM | [`ChooseNextStepDelegate`](src/main/java/io/miragon/miravelo/damage/adapter/inbound/cibseven/ChooseNextStepDelegate.java) through the port [`NextStepAdvisor`](src/main/java/io/miragon/miravelo/damage/application/port/outbound/NextStepAdvisor.java) and the adapter of the active Spring profile | the `cibseven-ai-agent` connector on an ad hoc sub-process |
| What the agent decides | one value, `nextStep`, from a fixed list (JSON schema) | which activity of the sub-process to start, again after every result, and when the work is done |
| Who routes | the exclusive gateway `Next step?` | the agent; the activities inside are its tools |
| Hand-off to a person | the gateway's default flow to `Assess damage` | the tool `assessDamage` (a user task), and `Review agent result` when the agent does not complete |
| Audit trail | `nextStep` and `nextStepReason` in the history | the chat log, one variable `cibseven-connect-ai-agent_<sub-process id>~<n>` per model call, and `agentOutput_outcome` |

**Own delegate.** `Look up contract` writes `coverage`. `Choose next step` asks the advisor for a `NextStepDecision`: one of `BOOK_REPAIR`, `ORDER_REPLACEMENT_BIKE` or `ASK_SERVICE_TEAM`, and a reason. The gateway routes on it. An answer of the model that names no valid step becomes `ASK_SERVICE_TEAM` in the adapter, and the gateway's default flow goes to the service team as well, so a doubtful case lands with a person. A failing call to the model fails the job: the engine retries it and shows an incident. The agent decides once; the process model decides everything else.

**AI Agent connector.** The sub-process `Handle damage report` is an ad hoc sub-process with the connector of [`cibseven-connect-ai-agent`](https://docs.cibseven.org/manual/latest/user-guide/process-engine/agentic-ad-hoc-subprocess/). Each activity inside without an incoming flow is a tool: its id is the tool's name, its documentation the description, `${toolParameter(...)}` in an input mapping a parameter, and `adHocResultVariables` what it returns. The engine runs every model call as a job (`agentic-ad-hoc-turn`) and starts the activities the agent asks for. A user task makes the agent wait; when the person completes it, the agent gets a new turn. The agent ends the work with its built-in tool `completeScope`. The gateway after the sub-process does not take the agent's word for it: it accepts the outcome `completed` only when `repairOrderId` or `replacementOrderId` is set, which only the delegates behind the tools write. An agent that stops without completing, completes without an order, or runs into its limits (`maxTurns` 5, `maxModelCalls` 10), goes to `Review agent result`.

**Fake, test and production.** The own delegate knows the LLM only through the port `NextStepAdvisor`, so the Spring profile picks the adapter:

| Profile | Adapter of `NextStepAdvisor` | Calls |
| --- | --- | --- |
| none (default) | [`FakeNextStepAdvisor`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/fake/FakeNextStepAdvisor.java) | nothing: it decides by keywords in the report, the same way on every run, and says `Fake advisor:` in its reason |
| `openai` | [`LlmNextStepAdvisor`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/llm/LlmNextStepAdvisor.java) with an OpenAI chat model | an OpenAI-compatible API (`llm.openai`): OpenAI, a local Ollama or a gateway |
| `anthropic` | [`LlmNextStepAdvisor`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/llm/LlmNextStepAdvisor.java) with an Anthropic chat model | the Anthropic API (`llm.anthropic`) |

[`LlmAdvisorConfiguration`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/llm/LlmAdvisorConfiguration.java) builds the LangChain4j chat model per profile. Both ask for the answer as JSON schema, share the prompt in [`NextStepAssistant`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/llm/NextStepAssistant.java) and read it into [`ModelDecision`](src/main/java/io/miragon/miravelo/damage/adapter/outbound/llm/ModelDecision.java), apart from the domain. The connector has no port: it is the adapter, and CIB seven ships it. It always calls the OpenAI-compatible API in `llm.openai`; the model passes it in through `${environment.getProperty('llm.openai.base-url')}` and `${environment.getProperty('llm.openai.model')}`. Locally that is a real model, such as Ollama; in the tests it is [`FakeLlm`](src/test/java/io/miragon/miravelo/damage/adapter/process/FakeLlm.java).

## Cook it

Without a key, with the fake advisor for the own delegate and a local Ollama for the connector:

```bash
ollama pull qwen3.8:27b
OPENAI_BASE_URL=http://localhost:11434/v1 OPENAI_MODEL=qwen3.8:27b ./mvnw spring-boot:run
```

With OpenAI for both routes:

```bash
OPENAI_API_KEY=<your key> ./mvnw spring-boot:run -Dspring-boot.run.profiles=openai
```

With Claude for the own delegate (the connector still uses `llm.openai`):

```bash
ANTHROPIC_API_KEY=<your key> OPENAI_BASE_URL=http://localhost:11434/v1 OPENAI_MODEL=qwen3.8:27b \
  ./mvnw spring-boot:run -Dspring-boot.run.profiles=anthropic
```

Report a damage to each process:

```bash
for key in damageReportDelegate damageReportAgent; do
  curl -X POST -H 'Content-Type: application/json' \
    -d '{"variables": {"contractId": {"value": "C-4711"}, "damageReport": {"value": "The rear brake is broken."}}}' \
    http://localhost:8080/engine-rest/process-definition/key/$key/start
done
```

Open the CIB seven Cockpit at <http://localhost:8080/webapp> and log in with `demo` / `demo`. Both instances end after a few seconds with a booked repair. In the delegate process, `nextStepReason` says why, and starts with `Fake advisor:` without a profile; in the agent process, `agentOutput` sums up what the agent did.

Then report `I crashed into a pole. The frame looks bent, I am not sure whether it can be fixed.` to `damageReportAgent`. The agent asks the service team, as in the screenshot above. Open `Assess damage` in the Tasklist, read the agent's question, fill in the assessment and complete it. The agent gets a new turn and goes on from your answer.

## Taste test

`./mvnw -B verify` tests each layer against the fake that fits it:

- **Process, own delegate:** [`DamageReportDelegateProcessTest`](src/test/java/io/miragon/miravelo/damage/adapter/process/DamageReportDelegateProcessTest.java) runs the model on the embedded engine with the real delegates and `FakeNextStepAdvisor`, the adapter of the default profile. The gateway follows each of the three decisions.
- **Process, AI Agent connector:** [`DamageReportAgentProcessTest`](src/test/java/io/miragon/miravelo/damage/adapter/process/DamageReportAgentProcessTest.java) runs the real connector against [`FakeLlm`](src/test/java/io/miragon/miravelo/damage/adapter/process/FakeLlm.java), a WireMock server that answers each request to `/v1/chat/completions` with the next scripted answer: a tool call or a text. The agent books a repair and completes; the agent waits for the service team and gets its answer in the next model call; the agent stops without completing, or completes without a booking, and the case goes to a person. The damage report reaches the model as process data, not as part of its task.
- **LLM adapters:** [`OpenAiNextStepAdvisorTest`](src/test/java/io/miragon/miravelo/damage/adapter/outbound/llm/OpenAiNextStepAdvisorTest.java) and [`AnthropicNextStepAdvisorTest`](src/test/java/io/miragon/miravelo/damage/adapter/outbound/llm/AnthropicNextStepAdvisorTest.java) call a WireMock server in the format of each API and check the request (key, JSON schema, damage report) and the decision they read back. An unknown or missing step becomes `ASK_SERVICE_TEAM`, a report cannot close its `<report>` block, and a failing call fails.
- **Fake and profiles:** [`FakeNextStepAdvisorTest`](src/test/java/io/miragon/miravelo/damage/adapter/outbound/fake/FakeNextStepAdvisorTest.java) checks the keyword rules; [`NextStepAdvisorProfilesTest`](src/test/java/io/miragon/miravelo/damage/adapter/outbound/NextStepAdvisorProfilesTest.java) checks that each profile activates exactly one adapter.

The job executor is off. [`ProcessJobs`](src/test/java/io/miragon/miravelo/damage/adapter/process/ProcessJobs.java) runs the due jobs and runs a tool's job before the agent's next step, so every test reads the same conversation.

## Take it home

- **Own delegate.** Copy the port `NextStepAdvisor`, the adapters in `adapter/outbound` and `ChooseNextStepDelegate`, plus `langchain4j`, `langchain4j-open-ai` and `langchain4j-anthropic` from `pom.xml`; drop the adapter of a provider you do not use. Put the decision on a service task with `asyncBefore`, so the model call runs in a job, and route on it with a gateway whose default flow goes to a person. Replace `NextStep` with your steps and the fake's keywords with rules of your domain.
- **AI Agent connector.** Add `cibseven-engine-plugin-connect` and `cibseven-connect-ai-agent`; the Spring Boot starter registers the Connect plugin, and the connector jar brings the engine plugin for the agentic sub-process. In the Modeler, choose the template `CIB seven AI Agent (ad hoc sub process)` from `element-templates/cibseven-ai-agent-adhoc.json` in the connector jar. Put the gateway on `agentOutput_outcome` after it.
- **Tests.** Copy `FakeLlm`, `ProcessJobs` and `@ProcessTest` for the process tests, the adapter tests for your provider, and add `wiremock-standalone`.

| Setting | Default | Meaning |
| --- | --- | --- |
| `spring.profiles.active` | none | `openai` or `anthropic` puts the own delegate on that API; none keeps it on the fake |
| `llm.openai.base-url` | `OPENAI_BASE_URL`, else `https://api.openai.com/v1` | OpenAI-compatible endpoint of the connector and of the profile `openai` |
| `llm.openai.model` | `OPENAI_MODEL`, else `gpt-6-luna` | model of the connector and of the profile `openai` |
| `llm.openai.api-key` | `OPENAI_API_KEY`, else `no-key` | key of the profile `openai`; the connector reads `OPENAI_API_KEY` itself |
| `llm.anthropic.base-url`, `llm.anthropic.model`, `llm.anthropic.api-key` | `ANTHROPIC_BASE_URL`, `ANTHROPIC_MODEL` (else `claude-haiku-5-5`), `ANTHROPIC_API_KEY` | the profile `anthropic` |
| `cibseven.agentic.maxModelCalls`, `cibseven.agentic.maxTurns` | 10, 5 in the model | limits of the agent, as properties of the sub-process |

## Kitchen notes

- **The agentic ad hoc sub-process is beta in CIB seven 3.0.** CIB's documentation says not to use it in production yet. The own delegate needs no beta feature.
- **Camunda 7 tools reject the model.** Camunda 7.24 cannot run an ad hoc sub-process, so `bpmn validate` and Camunda 7 linters report `damage-report-agent.bpmn` as not deployable. CIB seven 3.0 deploys and runs it.
- **The connector reads its endpoint only from the environment.** `OPENAI_BASE_URL` is not a system property, so a test cannot set it. The model passes `baseUrl` and `model` from Spring's `environment` bean instead, so the tests can point it at `FakeLlm` through `llm.openai.base-url`.
- **`OPENAI_API_KEY` only goes to `OPENAI_BASE_URL`.** The connector sends the key only to the endpoint in `OPENAI_BASE_URL`, or to OpenAI when it is not set. `llm.openai.base-url` defaults to `OPENAI_BASE_URL` for this reason; set the variable, not only the property, for another provider that needs a key.
- **Without `asyncBefore` the first turn runs in the caller's transaction.** The request that starts the process waits for the model. `asyncBefore` on the sub-process and on `Choose next step` moves the model calls into jobs, with retries and an incident when the provider is down.
- **An ended sub-process is not a finished job.** The sub-process also ends when the agent answers without `completeScope` or hits a limit, and `completeScope` itself is only the agent's claim. The gateway checks both `agentOutput_outcome` and the order ids the delegates wrote; a test shows that an agent completing without a booking lands with a person.
- **The tool id is what the model reads.** The tools are named `lookUpContract`, not `serviceTask_lookUpContract`. Write their documentation for the model.
- **Return text or numbers from tools.** Dates, JSON and objects reach the agent only as a type placeholder. Name what a tool returns in `adHocResultVariables`, also for a user task, where the connector would otherwise take the form fields.
- **Customer text is data, not task.** The damage report goes into `contextVariables`, not into `message`, and into a `<report>` block in the delegate's prompt, without its angle brackets, so it cannot close the block. That limits prompt injection, but does not stop it: the services behind the tools must still check what they are asked to do.
- **The agent may see a tool still running.** `Book repair` is `asyncBefore`, so a failing workshop call does not repeat the model call. The agent's next step may run before that job and see the tool as `waiting`; the agent then gets a new turn when the tool finishes.
- **The chat log is serialized Java in the Community Edition.** Cockpit shows `cibseven-connect-ai-agent_*` as Object values; the Agent Chat tab that renders them is Enterprise only.
- **Keep LangChain4j on the connector's version.** Both routes share one LangChain4j on the classpath; Dependabot ignores it for this reason.
- **The fake decides, it does not think.** `FakeNextStepAdvisor` only matches keywords, so a run without a profile proves the process, not the prompt. Try the prompt with the profile `openai` or `anthropic` before you rely on it.
- **Without a profile, the fake decides, also in a deployment.** It logs a warning at startup; set the profile wherever a real decision is wanted.
- **A profile with an LLM fails fast without its settings.** The adapter builds its client at startup, so a missing key under the profile `anthropic` stops the application instead of failing in the first job.
- **Demo only:** the `demo` user, the JWT secret of the web client in `application.yaml`, the in-memory H2 database and the services, which only log and return fixed values.

## Variations

The connector also works on a plain service task, the AI Agent service task, with Java `@Tool` classes or MCP servers as tools. Choose it when the model answers in one go and no tool waits for a person. A recipe for agentic orchestration on Camunda 8 follows ([#269](https://github.com/Miragon/process-engine-recipes/issues/269)).
