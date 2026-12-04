# AGENTS.md

Open this folder as the project. Build with `./mvnw -B verify`; it needs Docker or Podman, because Camunda Process Test starts Camunda in a container. The seven process tests run against `FakeLlm`, a WireMock server that plays the OpenAI chat completions API. Tests never call a real LLM. Versions live in `pom.xml` and `stack/docker-compose.yml`; keep `camunda/camunda` in the stack on the version of `camunda.version`, and `langchain4j.version` on the version that `connector-agentic-ai` brings. `./orca-setup.sh` prepares a fresh worktree.

The recipe shows two ways to let an AI agent choose the next step, side by side on the same damage report:

| Model in `src/main/resources/bpmn/` | Route |
| --- | --- |
| `damage-report-worker.bpmn` | own job worker: `ChooseNextStepWorker` calls the LLM through the port `NextStepAdvisor`, a gateway routes on `nextStep` |
| `damage-report-agent.bpmn` | AI Agent Sub-process (`.v2` template) on an ad hoc sub-process, whose activities are the agent's tools |

Keep both processes on the same four activities (look up contract, book repair, order replacement bike, assess damage) and the same job types and workers, so they stay comparable. A change to one route's behaviour gets a test in its test class. Every path that hands the case to a person stays: the gateway's default flow in the worker route; the gateway on `agent.responseJson.handled` and the boundary event `AGENT_LIMIT_REACHED` in the agent route. The domain, the services and the LLM adapter are the same as in `cibseven-agentic-orchestration`; keep them alike.

Change the models with the bpmn CLI (`npx -y @miragon/bpmn-cli@0.10.0`), not by hand, and keep `bpmn validate --strict` clean. The AI Agent configuration is the `zeebe:input` list of `subProcess_handleDamageReport`, with the names of the element template `io.camunda.connectors.agenticai.ai-agent-subprocess.v2`. Keep the response format `text` with `parseJson`: the JSON format stopped tool calls on Ollama. The tool ids inside the ad hoc sub-process are the names the model sees: camelCase without a type prefix, and their documentation is written for the model.

The layering follows process-engine-blueprints: job workers in `adapter/inbound/camunda`, the LLM adapter in `adapter/outbound/llm`, the port in `application/port/outbound`, the decision types in `domain`. The services in `application/service` are logging stubs. Do not add persistence or a frontend.

In tests, script the model with `FakeLlm.answersInOrder(...)` and `FakeLlm.toolCall(...)` / `FakeLlm.text(...)`. It answers a streaming request, as the connector sends, with server-sent events and a separate usage chunk, and the worker's plain request with one JSON document. Complete user tasks with `CamundaProcessTestContext.completeUserTask(...)`.
