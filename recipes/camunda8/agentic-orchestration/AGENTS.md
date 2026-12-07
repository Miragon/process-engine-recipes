# AGENTS.md

Open this folder as the project. Build with `./mvnw -B verify`; it needs Docker or Podman, because Camunda Process Test starts Camunda in a container. Tests never call a real LLM: the process tests of the worker route run under the profile `fake` with `FakeDamageTriage` from `src/test`, those of the agent route `FakeLlm`, a WireMock server that plays the OpenAI chat completions API, and the LLM adapters have their own WireMock tests. Versions live in `pom.xml` and `stack/docker-compose.yml`; keep `camunda/camunda` in the stack on the version of `camunda.version`, and `langchain4j.version` on the version that `connector-agentic-ai` brings. `./orca-setup.sh` prepares a fresh worktree.

The recipe shows two ways to let an AI agent choose the next step, side by side on the same damage report:

| Model in `src/main/resources/bpmn/` | Route |
| --- | --- |
| `damage-report-worker.bpmn` | own job worker: `TriageDamageWorker` asks the port `DamageTriage`, a gateway routes on `nextStep` |
| `damage-report-agent.bpmn` | AI Agent Sub-process (`.v2` template) on an ad hoc sub-process, whose activities are the agent's tools |

Keep both processes on the same four activities (look up contract, book repair, order replacement bike, assess damage) and the same job types and workers, so they stay comparable. A change to one route's behaviour gets a test in its test class. Every path that hands the case to a person stays: the gateway's default flow in the worker route; the gateway in the agent route, which takes `handled` only as a boolean and only with an order id the tools wrote, and the boundary event `AGENT_LIMIT_REACHED`. Map every value that gateway needs out of its tool. The domain, the services and the adapters of `DamageTriage` are the same as in `cibseven-agentic-orchestration`; keep them alike.

Change the models with the bpmn CLI (`npx -y @miragon/bpmn-cli@0.10.0`), not by hand, and keep `bpmn validate --strict` clean. The AI Agent configuration is the `zeebe:input` list of `subProcess_handleDamageReport`, with the names of the element template `io.camunda.connectors.agenticai.ai-agent-subprocess.v2`. Keep the response format `text` with `parseJson`: the JSON format stopped tool calls on Ollama. `scripts/lint-bpmn.sh recipes/camunda8/agentic-orchestration` from the repository root lints them with `.bpmnlintrc`: no errors; `worker-topic-naming` is a warning because Camunda fixes the job type of the AI Agent Sub-process, and the three legacy-secret warnings stay because the embedded runtime resolves `{{secrets.*}}`. The tool ids follow the id convention like every other element; write their documentation for the model.

The layering follows process-engine-blueprints: job workers in `adapter/inbound/camunda`, the adapters of `DamageTriage` in `adapter/outbound/llm` (Ollama without a profile, Claude with `anthropic`; the fake lives in `src/test` under the profile `fake`; exactly one is active, `DamageTriageProfilesTest` checks it), the port in `application/port/outbound`, the decision types in `domain`. The services in `application/service` are logging stubs. Do not add persistence or a frontend.

In tests, script the model with `FakeLlm.answersInOrder(...)` and `FakeLlm.toolCall(...)` / `FakeLlm.text(...)`. It answers with server-sent events and a separate usage chunk, because the connector streams. Complete user tasks with `CamundaProcessTestContext.completeUserTask(...)`.
