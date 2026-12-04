# AGENTS.md

Open this folder as the project. Build with `./mvnw -B verify`; it runs the six process tests against `FakeLlm`, a WireMock server that plays the OpenAI chat completions API. Tests never call a real LLM. Versions live in `pom.xml`; `langchain4j.version` stays on the version that `cibseven-connect-ai-agent` brings.

The recipe shows two ways to let an AI agent choose the next step, side by side on the same damage report:

| Model in `src/main/resources/bpmn/` | Route |
| --- | --- |
| `damage-report-delegate.bpmn` | own delegate: `ChooseNextStepDelegate` calls the LLM through the port `NextStepAdvisor`, a gateway routes on `nextStep` |
| `damage-report-agent.bpmn` | AI Agent connector on an ad hoc sub-process, whose activities are the agent's tools |

Keep both processes on the same four activities (look up contract, book repair, order replacement bike, assess damage) and the same delegates, so they stay comparable. A change to one route's behaviour gets a test in its test class. Every path that hands the case to a person stays: the gateway's default flow in the delegate route, and the gateway on `agentOutput_outcome` in the agent route.

Change the models with the bpmn CLI (`npx -y @miragon/bpmn-cli@0.10.0`), not by hand. `bpmn validate` reports `W_C7_DEPLOY_AD_HOC_SUBPROCESS` for `damage-report-agent.bpmn`: that is the Camunda 7 profile; CIB seven 3.0 runs ad hoc sub-processes. The tool ids inside the ad hoc sub-process are the names the model sees: camelCase without a type prefix, and their documentation is written for the model.

The layering follows process-engine-blueprints: delegates in `adapter/inbound/cibseven`, the LLM adapter in `adapter/outbound/llm`, the port in `application/port/outbound`, the decision types in `domain`. The services in `application/service` are logging stubs. Do not add persistence or a frontend.

In tests, script the model with `FakeLlm.answersInOrder(...)` and `FakeLlm.toolCall(...)` / `FakeLlm.text(...)`, and run jobs with `ProcessJobs.runUntilIdle(...)`. It runs a tool's job before the agent's next step; keep that order, or the scripted conversations no longer match.
