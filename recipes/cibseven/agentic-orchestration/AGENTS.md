# AGENTS.md

Open this folder as the project. Build with `./mvnw -B verify`. Tests never call a real LLM: the process tests of the delegate route run under the profile `fake` with `FakeDamageTriage` from `src/test`, those of the agent route `FakeLlm`, a WireMock server that plays the OpenAI chat completions API, and the LLM adapters have their own WireMock tests. Versions live in `pom.xml`; `langchain4j.version` stays on the version that `cibseven-connect-ai-agent` brings.

The recipe shows two ways to let an AI agent choose the next step, side by side on the same damage report:

| Model in `src/main/resources/bpmn/` | Route |
| --- | --- |
| `damage-report-delegate.bpmn` | own delegate: `TriageDamageDelegate` asks the port `DamageTriage`, a gateway routes on `nextStep` |
| `damage-report-agent.bpmn` | AI Agent connector on an ad hoc sub-process, whose activities are the agent's tools |

Keep both processes on the same four activities (look up contract, book repair, order replacement bike, assess damage) and the same delegates, so they stay comparable. A change to one route's behaviour gets a test in its test class. Every path that hands the case to a person stays: the gateway's default flow in the delegate route, and in the agent route the gateway that takes `completed` only with an order id the delegates wrote.

Change the models with the bpmn CLI (`npx -y @miragon/bpmn-cli@0.10.0`), not by hand. `bpmn validate` reports `W_C7_DEPLOY_AD_HOC_SUBPROCESS` for `damage-report-agent.bpmn`: that is the Camunda 7 profile; CIB seven 3.0 runs ad hoc sub-processes. `scripts/lint-bpmn.sh recipes/cibseven/agentic-orchestration` from the repository root lints them with `.bpmnlintrc`, the strict rules, without findings; keep it so. The tool ids follow the id convention like every other element; write their documentation for the model.

The layering follows process-engine-blueprints: delegates in `adapter/inbound/cibseven`, the adapters of `DamageTriage` in `adapter/outbound/llm` (Ollama without a profile, Claude with `anthropic`; the fake lives in `src/test` under the profile `fake`), the port in `application/port/outbound`, the decision types in `domain`. Exactly one adapter is active per profile, and `DamageTriageProfilesTest` checks it; a new provider gets its own profile, adapter and WireMock test, and shares the prompt in `DamageTriageAssistant`. The services in `application/service` are logging stubs. Do not add persistence or a frontend.

In tests, script the model with `FakeLlm.answersInOrder(...)` and `FakeLlm.toolCall(...)` / `FakeLlm.text(...)`, and run jobs with `ProcessJobs.runUntilIdle(...)`. It runs a tool's job before the agent's next step; keep that order, or the scripted conversations no longer match.
